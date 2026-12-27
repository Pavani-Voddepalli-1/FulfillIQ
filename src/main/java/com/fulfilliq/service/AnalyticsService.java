package com.fulfilliq.service;

import com.fulfilliq.dto.EnterpriseDtos.*;
import com.fulfilliq.entity.*;
import com.fulfilliq.repository.*;
import com.fulfilliq.security.AccessGuard;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.*;

@Service
public class AnalyticsService {

    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final OrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;
    private final StockTransferRepository transferRepository;
    private final AccessGuard accessGuard;

    public AnalyticsService(WarehouseRepository warehouseRepository,
                            ProductRepository productRepository,
                            InventoryRepository inventoryRepository,
                            OrderRepository orderRepository,
                            ShipmentRepository shipmentRepository,
                            StockTransferRepository transferRepository,
                            AccessGuard accessGuard) {
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.orderRepository = orderRepository;
        this.shipmentRepository = shipmentRepository;
        this.transferRepository = transferRepository;
        this.accessGuard = accessGuard;
    }

    @Transactional(readOnly = true)
    public AnalyticsSummaryDto buildSummary() {
        Set<Long> scopedIds = accessGuard.scopedWarehouseIdsOrNull();

        List<Warehouse> warehouses = warehouseRepository.findAll().stream()
                .filter(w -> scopedIds == null || scopedIds.contains(w.getId()))
                .toList();
        List<Product> products = productRepository.findAll();
        List<Inventory> inventories = inventoryRepository.findAll().stream()
                .filter(i -> scopedIds == null || scopedIds.contains(i.getWarehouse().getId()))
                .toList();
        List<Order> orders = orderRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(o -> scopedIds == null || scopedIds.contains(o.getAllocatedWarehouse().getId()))
                .toList();
        List<Shipment> shipments = shipmentRepository.findAllByOrderByDispatchedAtDesc().stream()
                .filter(s -> scopedIds == null || scopedIds.contains(s.getWarehouse().getId()))
                .toList();
        List<StockTransfer> transfers = transferRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(t -> scopedIds == null
                        || scopedIds.contains(t.getSourceWarehouse().getId())
                        || scopedIds.contains(t.getDestinationWarehouse().getId()))
                .toList();

        long totalOrders = orders.size();
        long fulfilledOrders = orders.stream()
                .filter(o -> o.getStatus() == OrderStatus.DELIVERED || o.getStatus() == OrderStatus.DISPATCHED || o.getStatus() == OrderStatus.IN_TRANSIT)
                .count();
        long cancelledOrders = orders.stream().filter(o -> o.getStatus() == OrderStatus.CANCELLED).count();
        long returnRequests = orders.stream().filter(o -> o.getStatus() == OrderStatus.RETURN_REQUESTED).count();

        long activeShipments = shipments.stream().filter(s -> s.getStatus() != ShipmentStatus.DELIVERED).count();
        long delayedShipments = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count();
        long pendingTransfers = transfers.stream().filter(t -> t.getStatus() == TransferStatus.REQUESTED).count();

        BigDecimal fulfilmentRate = percentage(fulfilledOrders, Math.max(1, totalOrders - cancelledOrders));
        BigDecimal cancellationRate = percentage(cancelledOrders, totalOrders);

        List<Order> deliveredWithTimes = orders.stream()
                .filter(o -> o.getDeliveredAt() != null && o.getCreatedAt() != null)
                .toList();
        BigDecimal avgHours = deliveredWithTimes.isEmpty()
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(deliveredWithTimes.stream()
                        .mapToDouble(o -> Duration.between(o.getCreatedAt(), o.getDeliveredAt()).toMinutes() / 60.0)
                        .average()
                        .orElse(0.0)).setScale(2, RoundingMode.HALF_UP);

        List<Order> activeOrders = orders.stream().filter(o -> o.getStatus() != OrderStatus.CANCELLED).toList();
        BigDecimal totalRevenue = activeOrders.stream()
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal avgOrderValue = activeOrders.isEmpty()
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : totalRevenue.divide(BigDecimal.valueOf(activeOrders.size()), 2, RoundingMode.HALF_UP);

        int avail = 0, reserved = 0, damaged = 0, incoming = 0, lowStock = 0, stockouts = 0;
        int totalUnitsSold = activeOrders.stream()
                .flatMap(o -> o.getItems().stream())
                .mapToInt(OrderItem::getQuantity)
                .sum();

        Map<Long, Integer> unitsByWh = new HashMap<>();
        Map<String, int[]> catStats = new LinkedHashMap<>();
        Map<String, Set<Long>> catProducts = new LinkedHashMap<>();

        for (Inventory inv : inventories) {
            avail += inv.getQuantityAvailable();
            reserved += inv.getQuantityReserved();
            damaged += inv.getQuantityDamaged();
            incoming += inv.getQuantityIncoming();
            if (inv.getQuantityAvailable() == 0) stockouts++;
            else if (inv.getQuantityAvailable() <= Math.max(5, inv.getProduct().getSafetyStock())) lowStock++;

            unitsByWh.merge(inv.getWarehouse().getId(), inv.getQuantityAvailable() + inv.getQuantityReserved(), Integer::sum);

            String cat = inv.getProduct().getCategory() != null ? inv.getProduct().getCategory() : "General";
            int[] arr = catStats.computeIfAbsent(cat, k -> new int[2]);
            arr[0] += inv.getQuantityAvailable();
            arr[1] += inv.getQuantityReserved();
            catProducts.computeIfAbsent(cat, k -> new HashSet<>()).add(inv.getProduct().getId());
        }

        // Ensure products with no inventory still appear in category counts
        for (Product p : products) {
            String cat = p.getCategory() != null ? p.getCategory() : "General";
            catStats.computeIfAbsent(cat, k -> new int[2]);
            catProducts.computeIfAbsent(cat, k -> new HashSet<>()).add(p.getId());
        }

        BigDecimal turnover = avail > 0
                ? BigDecimal.valueOf(totalUnitsSold).divide(BigDecimal.valueOf(avail), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        Map<Long, Long> ordersByWh = new HashMap<>();
        for (Order o : orders) {
            ordersByWh.merge(o.getAllocatedWarehouse().getId(), 1L, Long::sum);
        }
        Map<Long, Long> delaysByWh = new HashMap<>();
        for (Shipment s : shipments) {
            if (s.getStatus() == ShipmentStatus.DELAYED) {
                delaysByWh.merge(s.getWarehouse().getId(), 1L, Long::sum);
            }
        }

        List<WarehousePerformanceDto> whPerf = warehouses.stream()
                .map(w -> {
                    int stored = unitsByWh.getOrDefault(w.getId(), 0);
                    int cap = Math.max(1, w.getCapacityUnits());
                    BigDecimal util = BigDecimal.valueOf(stored)
                            .multiply(new BigDecimal("100"))
                            .divide(BigDecimal.valueOf(cap), 2, RoundingMode.HALF_UP);
                    return new WarehousePerformanceDto(
                            w.getId(), w.getCode(), w.getName(), w.getCity(),
                            w.getStatus() != null ? w.getStatus().name() : (w.isActive() ? "ACTIVE" : "INACTIVE"),
                            cap, stored, util,
                            ordersByWh.getOrDefault(w.getId(), 0L),
                            delaysByWh.getOrDefault(w.getId(), 0L),
                            w.getFulfilmentCost()
                    );
                })
                .toList();

        List<CategoryStockDto> categoryBreakdown = catStats.entrySet().stream()
                .map(e -> new CategoryStockDto(
                        e.getKey(), e.getValue()[0], e.getValue()[1], catProducts.get(e.getKey()).size()))
                .toList();

        return new AnalyticsSummaryDto(
                totalOrders, fulfilledOrders, cancelledOrders, activeShipments, delayedShipments,
                pendingTransfers, returnRequests, fulfilmentRate, cancellationRate, avgHours,
                totalRevenue, avgOrderValue, avail, reserved, damaged, incoming,
                lowStock, stockouts, turnover, whPerf, categoryBreakdown
        );
    }

    @Transactional(readOnly = true)
    public String exportOrdersCsv() {
        if (!accessGuard.hasGlobalWarehouseAccess(accessGuard.requireUser())) {
            throw new AccessDeniedException("Only Admin, Operations Manager, or Business Analyst can export all orders.");
        }
        List<Order> orders = orderRepository.findAllByOrderByCreatedAtDesc();
        StringBuilder sb = new StringBuilder();
        sb.append("Order Number,Customer Name,Customer Email,Warehouse,Split Fulfilment,Status,Items Total,Fulfilment Cost,Total Amount,Created At\n");
        for (Order o : orders) {
            sb.append(csv(o.getOrderNumber())).append(',')
                    .append(csv(o.getCustomerName())).append(',')
                    .append(csv(o.getCustomerEmail())).append(',')
                    .append(csv(o.getAllocatedWarehouse().getCode())).append(',')
                    .append(o.isSplitFulfilment()).append(',')
                    .append(csv(o.getStatus().name())).append(',')
                    .append(o.getItemsTotal()).append(',')
                    .append(o.getFulfilmentCost()).append(',')
                    .append(o.getTotalAmount()).append(',')
                    .append(csv(o.getCreatedAt().toString())).append('\n');
        }
        return sb.toString();
    }

    private BigDecimal percentage(long part, long whole) {
        if (whole <= 0) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        return BigDecimal.valueOf(part)
                .multiply(new BigDecimal("100"))
                .divide(BigDecimal.valueOf(whole), 2, RoundingMode.HALF_UP);
    }

    private String csv(String val) {
        if (val == null) return "\"\"";
        return "\"" + val.replace("\"", "\"\"") + "\"";
    }
}
