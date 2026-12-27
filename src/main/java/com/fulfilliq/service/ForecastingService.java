package com.fulfilliq.service;

import com.fulfilliq.dto.EnterpriseDtos.ForecastItemDto;
import com.fulfilliq.entity.*;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.OrderRepository;
import com.fulfilliq.repository.ProductRepository;
import com.fulfilliq.security.AccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Computes demand intelligence and replenishment recommendations strictly from
 * real recorded order history and current warehouse stock levels.
 * Clearly distinguishes actual historical demand from baseline safety-stock guidance
 * when order history is insufficient.
 */
@Service
public class ForecastingService {

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final OrderRepository orderRepository;
    private final AccessGuard accessGuard;

    public ForecastingService(ProductRepository productRepository,
                              InventoryRepository inventoryRepository,
                              OrderRepository orderRepository,
                              AccessGuard accessGuard) {
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.orderRepository = orderRepository;
        this.accessGuard = accessGuard;
    }

    @Transactional(readOnly = true)
    public List<ForecastItemDto> generateForecasts() {
        Set<Long> scopedIds = accessGuard.scopedWarehouseIdsOrNull();
        List<Product> products = productRepository.findAll();
        List<Inventory> inventories = inventoryRepository.findAll().stream()
                .filter(i -> scopedIds == null || scopedIds.contains(i.getWarehouse().getId()))
                .toList();
        List<Order> nonCancelledOrders = orderRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(o -> o.getStatus() != OrderStatus.CANCELLED)
                .filter(o -> scopedIds == null || scopedIds.contains(o.getAllocatedWarehouse().getId()))
                .toList();

        Map<Long, Integer> availMap = new HashMap<>();
        Map<Long, Integer> reservedMap = new HashMap<>();
        Map<Long, Integer> incomingMap = new HashMap<>();
        for (Inventory inv : inventories) {
            Long pid = inv.getProduct().getId();
            availMap.merge(pid, inv.getQuantityAvailable(), Integer::sum);
            reservedMap.merge(pid, inv.getQuantityReserved(), Integer::sum);
            incomingMap.merge(pid, inv.getQuantityIncoming(), Integer::sum);
        }

        Map<Long, Integer> soldMap = new HashMap<>();
        Instant earliestOrder = null;
        for (Order order : nonCancelledOrders) {
            if (earliestOrder == null || order.getCreatedAt().isBefore(earliestOrder)) {
                earliestOrder = order.getCreatedAt();
            }
            for (OrderItem item : order.getItems()) {
                soldMap.merge(item.getProduct().getId(), item.getQuantity(), Integer::sum);
            }
        }

        long spanDays = earliestOrder != null
                ? Math.max(7, Duration.between(earliestOrder, Instant.now()).toDays() + 1)
                : 30;

        List<ForecastItemDto> result = new ArrayList<>();
        for (Product product : products) {
            Long pid = product.getId();
            int available = availMap.getOrDefault(pid, 0);
            int reserved = reservedMap.getOrDefault(pid, 0);
            int incoming = incomingMap.getOrDefault(pid, 0);
            int sold = soldMap.getOrDefault(pid, 0);

            boolean hasRealHistory = sold > 0;
            BigDecimal avgDailyDemand = hasRealHistory
                    ? BigDecimal.valueOf(sold).divide(BigDecimal.valueOf(spanDays), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            int projected30Days = hasRealHistory
                    ? (int) Math.ceil(avgDailyDemand.doubleValue() * 30.0)
                    : product.getReorderPoint();

            int reorderPoint = Math.max(
                    product.getReorderPoint(),
                    hasRealHistory ? (int) Math.ceil(avgDailyDemand.doubleValue() * product.getLeadTimeDays()) + product.getSafetyStock() : product.getReorderPoint()
            );

            int effectivePosition = available + incoming;
            int recommendedQty = Math.max(0, (reorderPoint + projected30Days) - effectivePosition);

            String riskLevel;
            if (available == 0) {
                riskLevel = "CRITICAL";
            } else if (available <= product.getSafetyStock()) {
                riskLevel = "HIGH";
            } else if (effectivePosition <= reorderPoint) {
                riskLevel = "MEDIUM";
            } else {
                riskLevel = "LOW";
            }

            String dataBasis = hasRealHistory
                    ? "Derived from " + sold + " recorded unit(s) over " + spanDays + "-day order window"
                    : "Baseline policy (insufficient order history recorded yet)";

            String recommendation;
            if (recommendedQty > 0) {
                recommendation = "Replenish " + recommendedQty + " unit(s) to cover projected demand and safety buffer.";
            } else {
                recommendation = "Stock position comfortably covers current reorder point and safety stock.";
            }

            String suggestedTransfer = findTransferSuggestion(pid, product, inventories);

            result.add(new ForecastItemDto(
                    pid, product.getSku(), product.getName(), product.getCategory(),
                    available, reserved, incoming, sold, avgDailyDemand,
                    projected30Days, reorderPoint, product.getSafetyStock(),
                    recommendedQty, riskLevel, dataBasis, recommendation, suggestedTransfer
            ));
        }

        result.sort(Comparator.comparingInt(item -> switch (item.riskLevel()) {
            case "CRITICAL" -> 0;
            case "HIGH" -> 1;
            case "MEDIUM" -> 2;
            default -> 3;
        }));
        return result;
    }

    private String findTransferSuggestion(Long productId, Product product, List<Inventory> allInventories) {
        List<Inventory> forProduct = allInventories.stream()
                .filter(i -> i.getProduct().getId().equals(productId))
                .toList();
        if (forProduct.size() < 2) {
            return null;
        }
        Inventory lowest = forProduct.stream()
                .min(Comparator.comparingInt(Inventory::getQuantityAvailable))
                .orElse(null);
        Inventory highest = forProduct.stream()
                .max(Comparator.comparingInt(Inventory::getQuantityAvailable))
                .orElse(null);

        if (lowest == null || highest == null || lowest.getWarehouse().getId().equals(highest.getWarehouse().getId())) {
            return null;
        }

        int targetMin = Math.max(product.getSafetyStock(), 5);
        int donorBuffer = Math.max(product.getReorderPoint(), 10);
        if (lowest.getQuantityAvailable() <= targetMin && highest.getQuantityAvailable() > donorBuffer) {
            int deficit = Math.max(1, targetMin + 4 - lowest.getQuantityAvailable());
            int surplus = highest.getQuantityAvailable() - donorBuffer;
            int qty = Math.min(deficit, surplus);
            if (qty > 0) {
                return "Move " + qty + " unit(s) from " + highest.getWarehouse().getCode()
                        + " to " + lowest.getWarehouse().getCode();
            }
        }
        return null;
    }
}
