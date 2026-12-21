package com.fulfilliq.service;

import com.fulfilliq.dto.AllocationResultDto;
import com.fulfilliq.dto.OrderResponse;
import com.fulfilliq.dto.PlaceOrderRequest;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.InsufficientInventoryException;
import com.fulfilliq.exception.InvalidOrderStateException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.OrderRepository;
import com.fulfilliq.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class OrderService {

    private static final DateTimeFormatter ORDER_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final OrderRepository orderRepository;
    private final InventoryRepository inventoryRepository;
    private final WarehouseRepository warehouseRepository;
    private final AllocationService allocationService;

    public OrderService(OrderRepository orderRepository,
                        InventoryRepository inventoryRepository,
                        WarehouseRepository warehouseRepository,
                        AllocationService allocationService) {
        this.orderRepository = orderRepository;
        this.inventoryRepository = inventoryRepository;
        this.warehouseRepository = warehouseRepository;
        this.allocationService = allocationService;
    }

    /**
     * Places a customer order in a single database transaction:
     * 1. Consolidates requested quantities sorted by productId (deadlock prevention).
     * 2. Uses AllocationService to rank eligible warehouses.
     * 3. Acquires PESSIMISTIC_WRITE row locks on the selected warehouse's inventory rows
     *    and re-checks available stock after locking to prevent overselling.
     * 4. If a concurrent order consumed stock between evaluation and lock acquisition,
     *    safely retries with the next best warehouse.
     */
    @Transactional
    public OrderResponse placeOrder(PlaceOrderRequest request) {
        Map<Long, Integer> requestedQuantities = allocationService.consolidateQuantities(request.items());
        Map<Long, Product> productsById = allocationService.loadProducts(requestedQuantities.keySet());

        Set<Long> excludedWarehouseIds = new HashSet<>();
        AllocationResultDto chosenAllocation = null;
        Warehouse allocatedWarehouse = null;
        List<Inventory> lockedInventories = null;

        while (true) {
            AllocationResultDto candidateAllocation = allocationService.evaluateWarehouses(
                    requestedQuantities, productsById, excludedWarehouseIds);

            Long candidateWarehouseId = candidateAllocation.selectedWarehouseId();
            List<Inventory> candidateLocked = new ArrayList<>();
            boolean allAvailable = true;

            // requestedQuantities is a TreeMap sorted by productId to avoid lock-order deadlocks.
            for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
                Long productId = entry.getKey();
                int needed = entry.getValue();

                Optional<Inventory> lockedOpt = inventoryRepository
                        .findByWarehouseIdAndProductIdForUpdate(candidateWarehouseId, productId);

                if (lockedOpt.isEmpty() || lockedOpt.get().getQuantityAvailable() < needed) {
                    allAvailable = false;
                    break;
                }
                candidateLocked.add(lockedOpt.get());
            }

            if (allAvailable) {
                chosenAllocation = candidateAllocation;
                allocatedWarehouse = warehouseRepository.findById(candidateWarehouseId)
                        .orElseThrow(() -> new ResourceNotFoundException("Warehouse not found with id: " + candidateWarehouseId));
                lockedInventories = candidateLocked;
                break;
            }

            // Concurrent request took stock from this warehouse; try the next best candidate.
            excludedWarehouseIds.add(candidateWarehouseId);
        }

        // Reserve inventory on all locked rows
        for (Inventory inventory : lockedInventories) {
            int qty = requestedQuantities.get(inventory.getProduct().getId());
            if (inventory.getQuantityAvailable() < qty) {
                throw new InsufficientInventoryException("Insufficient inventory during reservation");
            }
            inventory.setQuantityAvailable(inventory.getQuantityAvailable() - qty);
            inventory.setQuantityReserved(inventory.getQuantityReserved() + qty);
        }
        inventoryRepository.saveAll(lockedInventories);

        // Build order and snapshot pricing/product details
        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setCustomerName(request.customerName().trim());
        order.setCustomerEmail(request.customerEmail().trim().toLowerCase());
        order.setShippingAddress(request.shippingAddress().trim());
        order.setAllocatedWarehouse(allocatedWarehouse);
        order.setStatus(OrderStatus.ALLOCATED);
        order.setAllocationScore(chosenAllocation.selectedScore());
        order.setAllocationReasoning(chosenAllocation.reasoning());

        BigDecimal itemsTotal = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
            Product product = productsById.get(entry.getKey());
            int qty = entry.getValue();
            OrderItem item = new OrderItem(product, qty, product.getUnitPrice());
            order.addItem(item);
            itemsTotal = itemsTotal.add(item.getLineTotal());
        }

        order.setItemsTotal(itemsTotal);
        order.setFulfilmentCost(allocatedWarehouse.getFulfilmentCost());
        order.setTotalAmount(itemsTotal.add(allocatedWarehouse.getFulfilmentCost()));

        Order savedOrder = orderRepository.save(order);
        return OrderResponse.from(savedOrder);
    }

    /**
     * Cancels an eligible order and restores inventory atomically.
     * Acquires a PESSIMISTIC_WRITE lock on the order row first so concurrent
     * cancel requests cannot restore stock twice.
     */
    @Transactional
    public OrderResponse cancelOrder(Long orderId, String reason) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException(
                    "Order " + order.getOrderNumber() + " is already cancelled. Duplicate cancellation is not allowed.");
        }
        if (order.getStatus() != OrderStatus.ALLOCATED) {
            throw new InvalidOrderStateException(
                    "Order " + order.getOrderNumber() + " cannot be cancelled in status: " + order.getStatus());
        }

        Long warehouseId = order.getAllocatedWarehouse().getId();

        // Sort items by productId so row locks match the exact ordering used in placeOrder.
        List<OrderItem> sortedItems = order.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .toList();

        for (OrderItem item : sortedItems) {
            Long productId = item.getProduct().getId();
            Inventory inventory = inventoryRepository
                    .findByWarehouseIdAndProductIdForUpdate(warehouseId, productId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Inventory record missing for warehouseId=" + warehouseId + ", productId=" + productId));

            int qty = item.getQuantity();
            inventory.setQuantityAvailable(inventory.getQuantityAvailable() + qty);
            inventory.setQuantityReserved(Math.max(0, inventory.getQuantityReserved() - qty));
            inventoryRepository.save(inventory);
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setCancellationReason(reason == null || reason.isBlank() ? "Cancelled by customer" : reason.trim());
        order.setCancelledAt(Instant.now());

        return OrderResponse.from(orderRepository.save(order));
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long id) {
        Order order = orderRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + id));
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderByOrderNumber(String orderNumber) {
        Order order = orderRepository.findWithDetailsByOrderNumberIgnoreCase(orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with number: " + orderNumber));
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrderHistory(String customerEmail, OrderStatus status) {
        boolean hasEmail = customerEmail != null && !customerEmail.isBlank();
        List<Order> orders;

        if (hasEmail && status != null) {
            orders = orderRepository.findByCustomerEmailIgnoreCaseAndStatusOrderByCreatedAtDesc(
                    customerEmail.trim(), status);
        } else if (hasEmail) {
            orders = orderRepository.findByCustomerEmailIgnoreCaseOrderByCreatedAtDesc(customerEmail.trim());
        } else if (status != null) {
            orders = orderRepository.findByStatusOrderByCreatedAtDesc(status);
        } else {
            orders = orderRepository.findAllByOrderByCreatedAtDesc();
        }

        return orders.stream().map(OrderResponse::from).toList();
    }

    private String generateOrderNumber() {
        String datePart = LocalDate.now().format(ORDER_DATE_FORMAT);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "ORD-" + datePart + "-" + randomPart;
    }
}
