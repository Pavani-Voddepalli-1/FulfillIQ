package com.fulfilliq.service;

import com.fulfilliq.dto.AllocationResultDto;
import com.fulfilliq.dto.AllocationResultDto.SplitAllocationLineDto;
import com.fulfilliq.dto.EnterpriseDtos.*;
import com.fulfilliq.dto.OrderResponse;
import com.fulfilliq.dto.PlaceOrderRequest;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.InsufficientInventoryException;
import com.fulfilliq.exception.InvalidOrderStateException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.integration.PaymentGatewayPort;
import com.fulfilliq.repository.*;
import com.fulfilliq.security.AccessGuard;
import com.fulfilliq.security.UserPrincipal;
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
    private final OrderAllocationRepository orderAllocationRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryMovementRepository movementRepository;
    private final WarehouseRepository warehouseRepository;
    private final ShipmentRepository shipmentRepository;
    private final AllocationService allocationService;
    private final AccessGuard accessGuard;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final EmailNotificationService emailNotificationService;
    private final PaymentGatewayPort paymentGatewayPort;

    public OrderService(OrderRepository orderRepository,
                        OrderAllocationRepository orderAllocationRepository,
                        InventoryRepository inventoryRepository,
                        InventoryMovementRepository movementRepository,
                        WarehouseRepository warehouseRepository,
                        ShipmentRepository shipmentRepository,
                        AllocationService allocationService,
                        AccessGuard accessGuard,
                        AuditService auditService,
                        NotificationService notificationService,
                        EmailNotificationService emailNotificationService,
                        PaymentGatewayPort paymentGatewayPort) {
        this.orderRepository = orderRepository;
        this.orderAllocationRepository = orderAllocationRepository;
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
        this.warehouseRepository = warehouseRepository;
        this.shipmentRepository = shipmentRepository;
        this.allocationService = allocationService;
        this.accessGuard = accessGuard;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.emailNotificationService = emailNotificationService;
        this.paymentGatewayPort = paymentGatewayPort;
    }

    @Transactional
    public OrderResponse placeOrder(PlaceOrderRequest request) {
        Map<Long, Integer> requestedQuantities = allocationService.consolidateQuantities(request.items());
        Map<Long, Product> productsById = allocationService.loadProducts(requestedQuantities.keySet());
        Optional<UserPrincipal> currentUser = accessGuard.currentUserOptional();
        String actorEmail = currentUser.map(UserPrincipal::getEmail).orElse(request.customerEmail().trim().toLowerCase());

        Set<Long> excludedWarehouseIds = new HashSet<>();
        AllocationResultDto chosenAllocation;
        Map<String, Inventory> lockedInventoryByKey;

        while (true) {
            AllocationResultDto candidate = allocationService.evaluateWarehouses(
                    requestedQuantities, productsById, excludedWarehouseIds);

            // Sort lock targets by (warehouseId, productId) to avoid deadlocks
            List<SplitAllocationLineDto> sortedPlan = candidate.splitPlan().stream()
                    .sorted(Comparator.comparing(SplitAllocationLineDto::warehouseId)
                            .thenComparing(SplitAllocationLineDto::productId))
                    .toList();

            Map<String, Inventory> candidateLocked = new LinkedHashMap<>();
            boolean allAvailable = true;
            Long failedWarehouseId = null;

            for (SplitAllocationLineDto line : sortedPlan) {
                Optional<Inventory> lockedOpt = inventoryRepository
                        .findByWarehouseIdAndProductIdForUpdate(line.warehouseId(), line.productId());
                if (lockedOpt.isEmpty() || lockedOpt.get().getQuantityAvailable() < line.quantity()) {
                    allAvailable = false;
                    failedWarehouseId = line.warehouseId();
                    break;
                }
                candidateLocked.put(line.warehouseId() + ":" + line.productId(), lockedOpt.get());
            }

            if (allAvailable) {
                chosenAllocation = candidate;
                lockedInventoryByKey = candidateLocked;
                break;
            }

            if (failedWarehouseId != null && !candidate.splitFulfilment()) {
                excludedWarehouseIds.add(failedWarehouseId);
            } else {
                throw new InsufficientInventoryException("Concurrent order consumed available stock. Please retry.");
            }
        }

        // Build order header
        Warehouse primaryWarehouse = warehouseRepository.findById(chosenAllocation.selectedWarehouseId())
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse not found: " + chosenAllocation.selectedWarehouseId()));

        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setCustomerName(request.customerName().trim());
        // If authenticated as CUSTOMER, enforce ownership email so customer orders are always traceable
        if (currentUser.isPresent() && currentUser.get().getRole() == Role.CUSTOMER) {
            order.setCustomerUserId(currentUser.get().getId());
            order.setCustomerEmail(currentUser.get().getEmail().toLowerCase());
        } else {
            order.setCustomerEmail(request.customerEmail().trim().toLowerCase());
        }
        order.setShippingAddress(request.shippingAddress().trim());
        order.setAllocatedWarehouse(primaryWarehouse);
        order.setSplitFulfilment(chosenAllocation.splitFulfilment());
        order.setStatus(OrderStatus.ALLOCATED);
        order.setAllocationScore(chosenAllocation.selectedScore());
        order.setAllocationReasoning(chosenAllocation.reasoning());

        BigDecimal itemsTotal = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
            Product product = productsById.get(entry.getKey());
            OrderItem item = new OrderItem(product, entry.getValue(), product.getUnitPrice());
            if (!chosenAllocation.splitFulfilment()) {
                item.setAllocatedWarehouseId(primaryWarehouse.getId());
            }
            order.addItem(item);
            itemsTotal = itemsTotal.add(item.getLineTotal());
        }

        // Calculate fulfilment cost across distinct warehouses used
        Set<Long> distinctWhs = new HashSet<>();
        BigDecimal totalFulfilmentCost = BigDecimal.ZERO;
        for (SplitAllocationLineDto line : chosenAllocation.splitPlan()) {
            if (distinctWhs.add(line.warehouseId())) {
                totalFulfilmentCost = totalFulfilmentCost.add(line.fulfilmentCost());
            }
        }

        order.setItemsTotal(itemsTotal);
        order.setFulfilmentCost(totalFulfilmentCost);
        order.setTotalAmount(itemsTotal.add(totalFulfilmentCost));

        PaymentMethod chosenMethod = request.paymentMethod() != null
                ? request.paymentMethod()
                : PaymentMethod.CASH_ON_DELIVERY;
        PaymentGatewayPort.PaymentOutcome payment = paymentGatewayPort.initiate(
                order.getOrderNumber(), order.getTotalAmount(), chosenMethod);
        order.setPaymentMethod(chosenMethod);
        order.setPaymentStatus(payment.status());
        order.setPaymentReference(payment.reference());

        Order savedOrder = orderRepository.save(order);

        // Reserve inventory, save OrderAllocation rows, and record immutable movement ledger entries
        List<OrderAllocation> savedAllocations = new ArrayList<>();
        for (SplitAllocationLineDto line : chosenAllocation.splitPlan()) {
            String key = line.warehouseId() + ":" + line.productId();
            Inventory inv = lockedInventoryByKey.get(key);
            int availBefore = inv.getQuantityAvailable();
            int resBefore = inv.getQuantityReserved();
            inv.setQuantityAvailable(availBefore - line.quantity());
            inv.setQuantityReserved(resBefore + line.quantity());
            inventoryRepository.save(inv);

            Warehouse wh = inv.getWarehouse();
            Product prod = inv.getProduct();
            OrderAllocation oa = orderAllocationRepository.save(new OrderAllocation(
                    savedOrder, wh, prod, line.quantity(), line.score(), line.fulfilmentCost(), line.reason()
            ));
            savedAllocations.add(oa);

            movementRepository.save(new InventoryMovement(
                    wh, prod, MovementType.RESERVATION, -line.quantity(),
                    availBefore, inv.getQuantityAvailable(), resBefore, inv.getQuantityReserved(),
                    "Reserved for order " + savedOrder.getOrderNumber(),
                    "ORDER", String.valueOf(savedOrder.getId()), actorEmail
            ));
        }

        auditService.record("ORDER_PLACED", "ORDER", savedOrder.getId(),
                savedOrder.getOrderNumber() + " allocated to " + primaryWarehouse.getCode()
                        + (savedOrder.isSplitFulfilment() ? " (split)" : "") + ", total " + savedOrder.getTotalAmount() + ".");

        notificationService.notifyRole(Role.OPERATIONS_MANAGER, NotificationType.NEW_ORDER,
                "New order placed", savedOrder.getOrderNumber() + " assigned to " + primaryWarehouse.getCode() + ".",
                "ORDER", savedOrder.getId());
        notificationService.notifyRole(Role.FULFILMENT_OPERATOR, NotificationType.NEW_ORDER,
                "Order ready for picking", savedOrder.getOrderNumber() + " is allocated and awaiting pick.",
                "ORDER", savedOrder.getId());
        if (savedOrder.getCustomerUserId() != null) {
            notificationService.notifyUser(savedOrder.getCustomerUserId(), NotificationType.ORDER_UPDATE,
                    "Order confirmed: " + savedOrder.getOrderNumber(),
                    "Your order has been confirmed and reserved for fulfilment. Payment status: "
                            + savedOrder.getPaymentStatus().name().replace('_', ' ') + ".",
                    "ORDER", savedOrder.getId());
        }
        emailNotificationService.send(
                savedOrder.getCustomerEmail(),
                "FulfillIQ Order Confirmation — " + savedOrder.getOrderNumber(),
                "Thank you for your order " + savedOrder.getOrderNumber()
                        + ". Total: INR " + savedOrder.getTotalAmount()
                        + ". Payment status: " + savedOrder.getPaymentStatus() + ".",
                "ORDER_CONFIRMATION"
        );

        return buildOrderResponse(savedOrder, savedAllocations);
    }

    @Transactional
    public OrderResponse startPicking(Long orderId) {
        Order order = lockOrder(orderId);
        accessGuard.requireOrderReadAccess(order);
        if (order.getStatus() != OrderStatus.ALLOCATED && order.getStatus() != OrderStatus.RESERVED) {
            throw new InvalidOrderStateException("Order must be ALLOCATED before picking can begin.");
        }
        order.setStatus(OrderStatus.PICKING);
        order.setPickingStartedAt(Instant.now());
        Order saved = orderRepository.save(order);
        auditService.record("ORDER_PICKING_STARTED", "ORDER", saved.getId(),
                "Started picking order " + saved.getOrderNumber() + ".");
        return toResponse(saved);
    }

    @Transactional
    public OrderResponse packOrder(Long orderId) {
        Order order = lockOrder(orderId);
        accessGuard.requireOrderReadAccess(order);
        if (order.getStatus() != OrderStatus.PICKING) {
            throw new InvalidOrderStateException("Order must be in PICKING status before packing confirmation.");
        }
        order.setStatus(OrderStatus.PACKED);
        order.setPackedAt(Instant.now());
        Order saved = orderRepository.save(order);
        auditService.record("ORDER_PACKED", "ORDER", saved.getId(),
                "Confirmed packing for order " + saved.getOrderNumber() + ".");
        notificationService.notifyRole(Role.WAREHOUSE_MANAGER, NotificationType.ORDER_UPDATE,
                "Order packed & ready for dispatch",
                saved.getOrderNumber() + " has been packed and awaits carrier handover.",
                "ORDER", saved.getId());
        return toResponse(saved);
    }

    @Transactional
    public OrderResponse dispatchOrder(Long orderId, DispatchOrderRequest request) {
        Order order = lockOrder(orderId);
        accessGuard.requireOrderReadAccess(order);
        if (order.getStatus() != OrderStatus.PACKED) {
            throw new InvalidOrderStateException("Order must be PACKED before dispatch.");
        }

        String actor = accessGuard.requireUser().getEmail();
        List<OrderAllocation> allocations = orderAllocationRepository.findByOrderId(order.getId());
        if (allocations.isEmpty()) {
            // Legacy V1 order fallback: release reserved count from primary warehouse
            Long whId = order.getAllocatedWarehouse().getId();
            for (OrderItem item : order.getItems()) {
                Inventory inv = inventoryRepository
                        .findByWarehouseIdAndProductIdForUpdate(whId, item.getProduct().getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Inventory record missing for dispatch."));
                int resBefore = inv.getQuantityReserved();
                inv.setQuantityReserved(Math.max(0, resBefore - item.getQuantity()));
                inventoryRepository.save(inv);
                movementRepository.save(new InventoryMovement(
                        inv.getWarehouse(), inv.getProduct(), MovementType.DISPATCH, -item.getQuantity(),
                        inv.getQuantityAvailable(), inv.getQuantityAvailable(), resBefore, inv.getQuantityReserved(),
                        "Dispatched order " + order.getOrderNumber(), "ORDER", String.valueOf(order.getId()), actor
                ));
            }
        } else {
            for (OrderAllocation oa : allocations) {
                Inventory inv = inventoryRepository
                        .findByWarehouseIdAndProductIdForUpdate(oa.getWarehouse().getId(), oa.getProduct().getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Inventory record missing for dispatch."));
                int resBefore = inv.getQuantityReserved();
                inv.setQuantityReserved(Math.max(0, resBefore - oa.getQuantity()));
                inventoryRepository.save(inv);
                movementRepository.save(new InventoryMovement(
                        inv.getWarehouse(), inv.getProduct(), MovementType.DISPATCH, -oa.getQuantity(),
                        inv.getQuantityAvailable(), inv.getQuantityAvailable(), resBefore, inv.getQuantityReserved(),
                        "Dispatched order " + order.getOrderNumber(), "ORDER", String.valueOf(order.getId()), actor
                ));
            }
        }

        Shipment shipment = new Shipment();
        shipment.setOrder(order);
        shipment.setWarehouse(order.getAllocatedWarehouse());
        shipment.setCarrier(request.carrier().trim());
        shipment.setTrackingReference(request.trackingReference() != null && !request.trackingReference().isBlank()
                ? request.trackingReference().trim().toUpperCase()
                : "TRK-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase());
        shipment.setStatus(ShipmentStatus.DISPATCHED);
        shipment.setEstimatedDeliveryDate(request.estimatedDeliveryDate() != null
                ? request.estimatedDeliveryDate()
                : LocalDate.now().plusDays(3));
        shipment.setDispatchedAt(Instant.now());
        shipment.setLastUpdateNote(request.note() != null && !request.note().isBlank()
                ? request.note().trim()
                : "Departed " + order.getAllocatedWarehouse().getName());
        shipmentRepository.save(shipment);

        order.setStatus(OrderStatus.DISPATCHED);
        order.setDispatchedAt(Instant.now());
        Order saved = orderRepository.save(order);

        auditService.record("ORDER_DISPATCHED", "ORDER", saved.getId(),
                "Dispatched " + saved.getOrderNumber() + " via " + shipment.getCarrier()
                        + " (" + shipment.getTrackingReference() + ").");
        if (saved.getCustomerUserId() != null) {
            notificationService.notifyUser(saved.getCustomerUserId(), NotificationType.ORDER_UPDATE,
                    "Order dispatched",
                    saved.getOrderNumber() + " has departed with " + shipment.getCarrier()
                            + ". Reference: " + shipment.getTrackingReference(),
                    "ORDER", saved.getId());
        }
        return toResponse(saved);
    }

    @Transactional
    public OrderResponse cancelOrder(Long orderId, String reason) {
        Order order = lockOrder(orderId);
        accessGuard.currentUserOptional().ifPresent(ignored -> accessGuard.requireOrderReadAccess(order));

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException(
                    "Order " + order.getOrderNumber() + " is already cancelled. Duplicate cancellation is not allowed.");
        }
        if (order.getStatus() != OrderStatus.ALLOCATED
                && order.getStatus() != OrderStatus.RESERVED
                && order.getStatus() != OrderStatus.PICKING) {
            throw new InvalidOrderStateException(
                    "Order " + order.getOrderNumber() + " cannot be cancelled in status: " + order.getStatus());
        }

        String actor = accessGuard.currentUserOptional().map(UserPrincipal::getEmail).orElse("system");
        restoreStockForOrder(order, MovementType.RELEASE, "Cancelled order " + order.getOrderNumber(), actor);

        order.setStatus(OrderStatus.CANCELLED);
        order.setCancellationReason(reason == null || reason.isBlank() ? "Cancelled by customer" : reason.trim());
        order.setCancelledAt(Instant.now());

        Order saved = orderRepository.save(order);
        auditService.record("ORDER_CANCELLED", "ORDER", saved.getId(),
                "Cancelled " + saved.getOrderNumber() + " and restored reserved inventory.");
        if (saved.getCustomerUserId() != null) {
            notificationService.notifyUser(saved.getCustomerUserId(), NotificationType.ORDER_UPDATE,
                    "Order cancelled: " + saved.getOrderNumber(),
                    "Your order has been cancelled and reserved inventory has been restored.",
                    "ORDER", saved.getId());
        }
        emailNotificationService.send(
                saved.getCustomerEmail(),
                "FulfillIQ Order Cancelled — " + saved.getOrderNumber(),
                "Order " + saved.getOrderNumber() + " has been cancelled. Reason: " + saved.getCancellationReason(),
                "ORDER_CANCELLED"
        );
        return toResponse(saved);
    }

    @Transactional
    public OrderResponse requestReturn(Long orderId, String reason) {
        Order order = lockOrder(orderId);
        accessGuard.requireOrderReadAccess(order);
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new InvalidOrderStateException("Only DELIVERED orders are eligible for a return request.");
        }
        order.setStatus(OrderStatus.RETURN_REQUESTED);
        order.setReturnReason(reason.trim());
        order.setReturnStatus("REQUESTED");
        order.setRefundStatus("PENDING");
        order.setReturnRequestedAt(Instant.now());
        Order saved = orderRepository.save(order);

        auditService.record("RETURN_REQUESTED", "ORDER", saved.getId(),
                "Return requested for " + saved.getOrderNumber() + ": " + reason.trim());
        notificationService.notifyRole(Role.OPERATIONS_MANAGER, NotificationType.RETURN_REQUEST,
                "Return request submitted",
                saved.getOrderNumber() + " requested a return: " + reason.trim(),
                "ORDER", saved.getId());
        return toResponse(saved);
    }

    @Transactional
    public OrderResponse processReturn(Long orderId, boolean approve, String note) {
        Order order = lockOrder(orderId);
        accessGuard.requireOrderReadAccess(order);
        if (order.getStatus() != OrderStatus.RETURN_REQUESTED) {
            throw new InvalidOrderStateException("Order is not awaiting return review.");
        }
        String actor = accessGuard.requireUser().getEmail();
        if (approve) {
            restoreStockForOrder(order, MovementType.RETURN,
                    "Return restocked for " + order.getOrderNumber(), actor);
            order.setStatus(OrderStatus.RETURNED);
            order.setReturnStatus("APPROVED");
            order.setRefundStatus("REFUNDED");
            auditService.record("RETURN_APPROVED", "ORDER", order.getId(),
                    "Approved return for " + order.getOrderNumber() + " and restocked inventory.");
        } else {
            order.setStatus(OrderStatus.DELIVERED);
            order.setReturnStatus("REJECTED");
            order.setRefundStatus("NOT_APPLICABLE");
            auditService.record("RETURN_REJECTED", "ORDER", order.getId(),
                    "Rejected return for " + order.getOrderNumber() + (note != null ? ": " + note : ""));
        }
        return toResponse(orderRepository.save(order));
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long id) {
        Order order = orderRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + id));
        accessGuard.requireOrderReadAccess(order);
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderByOrderNumber(String orderNumber) {
        Order order = orderRepository.findWithDetailsByOrderNumberIgnoreCase(orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with number: " + orderNumber));
        accessGuard.requireOrderReadAccess(order);
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrderHistory(String customerEmail, OrderStatus status) {
        UserPrincipal user = accessGuard.requireUser();
        boolean hasEmail = customerEmail != null && !customerEmail.isBlank();

        List<Order> orders;
        if (user.getRole() == Role.CUSTOMER) {
            orders = orderRepository.findByCustomerEmailIgnoreCaseOrderByCreatedAtDesc(user.getEmail());
            if (status != null) {
                orders = orders.stream().filter(o -> o.getStatus() == status).toList();
            }
        } else {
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

            if (accessGuard.isWarehouseScopedRole(user.getRole())) {
                Set<Long> allowed = user.getAssignedWarehouseIds();
                orders = orders.stream()
                        .filter(o -> allowed.contains(o.getAllocatedWarehouse().getId())
                                || orderAllocationRepository.findByOrderId(o.getId()).stream()
                                .anyMatch(a -> allowed.contains(a.getWarehouse().getId())))
                        .toList();
            }
        }

        return orders.stream().map(this::toResponse).toList();
    }

    private void restoreStockForOrder(Order order, MovementType type, String reason, String actor) {
        List<OrderAllocation> allocations = orderAllocationRepository.findByOrderId(order.getId());
        if (allocations.isEmpty()) {
            Long whId = order.getAllocatedWarehouse().getId();
            List<OrderItem> sortedItems = order.getItems().stream()
                    .sorted(Comparator.comparing(i -> i.getProduct().getId()))
                    .toList();
            for (OrderItem item : sortedItems) {
                Inventory inv = inventoryRepository
                        .findByWarehouseIdAndProductIdForUpdate(whId, item.getProduct().getId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Inventory record missing for warehouseId=" + whId + ", productId=" + item.getProduct().getId()));
                int availBefore = inv.getQuantityAvailable();
                int resBefore = inv.getQuantityReserved();
                inv.setQuantityAvailable(availBefore + item.getQuantity());
                if (type == MovementType.RELEASE) {
                    inv.setQuantityReserved(Math.max(0, resBefore - item.getQuantity()));
                }
                inventoryRepository.save(inv);
                movementRepository.save(new InventoryMovement(
                        inv.getWarehouse(), inv.getProduct(), type, item.getQuantity(),
                        availBefore, inv.getQuantityAvailable(), resBefore, inv.getQuantityReserved(),
                        reason, "ORDER", String.valueOf(order.getId()), actor
                ));
            }
        } else {
            List<OrderAllocation> sorted = allocations.stream()
                    .sorted(Comparator.comparing((OrderAllocation a) -> a.getWarehouse().getId())
                            .thenComparing(a -> a.getProduct().getId()))
                    .toList();
            for (OrderAllocation oa : sorted) {
                Inventory inv = inventoryRepository
                        .findByWarehouseIdAndProductIdForUpdate(oa.getWarehouse().getId(), oa.getProduct().getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Inventory record missing for restoration."));
                int availBefore = inv.getQuantityAvailable();
                int resBefore = inv.getQuantityReserved();
                inv.setQuantityAvailable(availBefore + oa.getQuantity());
                if (type == MovementType.RELEASE) {
                    inv.setQuantityReserved(Math.max(0, resBefore - oa.getQuantity()));
                }
                inventoryRepository.save(inv);
                movementRepository.save(new InventoryMovement(
                        inv.getWarehouse(), inv.getProduct(), type, oa.getQuantity(),
                        availBefore, inv.getQuantityAvailable(), resBefore, inv.getQuantityReserved(),
                        reason, "ORDER", String.valueOf(order.getId()), actor
                ));
            }
        }
    }

    private Order lockOrder(Long orderId) {
        return orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
    }

    private OrderResponse toResponse(Order order) {
        List<OrderAllocation> allocations = orderAllocationRepository.findByOrderId(order.getId());
        return buildOrderResponse(order, allocations);
    }

    private OrderResponse buildOrderResponse(Order order, List<OrderAllocation> allocations) {
        boolean isCustomer = accessGuard.currentUserOptional()
                .map(u -> u.getRole() == Role.CUSTOMER)
                .orElse(false);

        if (isCustomer) {
            OrderResponse full = OrderResponse.from(order, List.of());
            return new OrderResponse(
                    full.id(),
                    full.orderNumber(),
                    full.customerName(),
                    full.customerEmail(),
                    full.shippingAddress(),
                    full.status(),
                    full.allocatedWarehouseId(),
                    full.allocatedWarehouseCode(),
                    full.allocatedWarehouseName(),
                    full.splitFulfilment(),
                    full.itemsTotal(),
                    full.fulfilmentCost(),
                    full.totalAmount(),
                    null,
                    "Your order has been assigned to an optimal fulfilment centre.",
                    full.cancellationReason(),
                    full.returnReason(),
                    full.returnStatus(),
                    full.refundStatus(),
                    full.paymentMethod(),
                    full.paymentStatus(),
                    full.paymentReference(),
                    full.items(),
                    List.of(),
                    full.createdAt(),
                    full.updatedAt(),
                    full.pickingStartedAt(),
                    full.packedAt(),
                    full.dispatchedAt(),
                    full.deliveredAt(),
                    full.cancelledAt(),
                    full.returnRequestedAt()
            );
        }

        List<OrderAllocationDto> allocDtos = allocations.stream()
                .map(OrderAllocationDto::from)
                .toList();
        return OrderResponse.from(order, allocDtos);
    }

    private String generateOrderNumber() {
        String datePart = LocalDate.now().format(ORDER_DATE_FORMAT);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "ORD-" + datePart + "-" + randomPart;
    }
}
