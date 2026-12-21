package com.fulfilliq.service;

import com.fulfilliq.config.AllocationProperties;
import com.fulfilliq.dto.AllocationCandidateDto;
import com.fulfilliq.dto.AllocationResultDto;
import com.fulfilliq.dto.OrderItemRequest;
import com.fulfilliq.entity.Inventory;
import com.fulfilliq.entity.Product;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.exception.InsufficientInventoryException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.ProductRepository;
import com.fulfilliq.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Explainable weighted-scoring warehouse allocation engine.
 *
 * Step 1: Filter to active warehouses that have enough stock for EVERY requested item.
 * Step 2: Normalize distance and fulfilment cost across eligible warehouses (0.0 = best, 1.0 = worst).
 * Step 3: Compute score = (distanceWeight * normDistance) + (costWeight * normCost). Lower score wins.
 * Step 4: Return the winning warehouse, full candidate breakdown, and plain-English reasoning.
 */
@Service
public class AllocationService {

    private static final int SCALE = 4;

    private final WarehouseRepository warehouseRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductRepository productRepository;
    private final AllocationProperties allocationProperties;

    public AllocationService(WarehouseRepository warehouseRepository,
                             InventoryRepository inventoryRepository,
                             ProductRepository productRepository,
                             AllocationProperties allocationProperties) {
        this.warehouseRepository = warehouseRepository;
        this.inventoryRepository = inventoryRepository;
        this.productRepository = productRepository;
        this.allocationProperties = allocationProperties;
    }

    @Transactional(readOnly = true)
    public AllocationResultDto previewAllocation(List<OrderItemRequest> items) {
        Map<Long, Integer> requestedQuantities = consolidateQuantities(items);
        Map<Long, Product> productsById = loadProducts(requestedQuantities.keySet());
        return evaluateWarehouses(requestedQuantities, productsById, Collections.emptySet());
    }

    /**
     * Evaluates all active warehouses (excluding any that just failed a concurrent lock check)
     * and returns the ranked allocation result with plain-English reasoning.
     */
    @Transactional(readOnly = true)
    public AllocationResultDto evaluateWarehouses(Map<Long, Integer> requestedQuantities,
                                                  Map<Long, Product> productsById,
                                                  Set<Long> excludedWarehouseIds) {
        List<Warehouse> activeWarehouses = warehouseRepository.findByActiveTrueOrderByCodeAsc().stream()
                .filter(w -> !excludedWarehouseIds.contains(w.getId()))
                .toList();

        if (activeWarehouses.isEmpty()) {
            throw new InsufficientInventoryException(
                    "No active warehouses with sufficient inventory are available to fulfil this order.");
        }

        List<Long> warehouseIds = activeWarehouses.stream().map(Warehouse::getId).toList();
        List<InventoryRepository.StockSnapshot> stockSnapshots = inventoryRepository.findStockSnapshots(
                warehouseIds, requestedQuantities.keySet());

        Map<Long, Map<Long, Integer>> stockByWarehouse = new HashMap<>();
        for (InventoryRepository.StockSnapshot snap : stockSnapshots) {
            stockByWarehouse
                    .computeIfAbsent(snap.getWarehouseId(), ignored -> new HashMap<>())
                    .put(snap.getProductId(), snap.getQuantityAvailable());
        }

        List<Warehouse> eligibleWarehouses = new ArrayList<>();
        Map<Long, String> ineligibleReasons = new LinkedHashMap<>();

        for (Warehouse warehouse : activeWarehouses) {
            Map<Long, Integer> warehouseStock = stockByWarehouse.getOrDefault(warehouse.getId(), Collections.emptyMap());
            List<String> shortages = new ArrayList<>();

            for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
                Long productId = entry.getKey();
                int needed = entry.getValue();
                int available = warehouseStock.getOrDefault(productId, 0);
                if (available < needed) {
                    Product product = productsById.get(productId);
                    String sku = product != null ? product.getSku() : "product#" + productId;
                    shortages.add(sku + " (needed " + needed + ", available " + available + ")");
                }
            }

            if (shortages.isEmpty()) {
                eligibleWarehouses.add(warehouse);
            } else {
                ineligibleReasons.put(warehouse.getId(), "Insufficient stock: " + String.join("; ", shortages));
            }
        }

        if (eligibleWarehouses.isEmpty()) {
            String details = ineligibleReasons.entrySet().stream()
                    .map(entry -> {
                        String code = activeWarehouses.stream()
                                .filter(w -> w.getId().equals(entry.getKey()))
                                .map(Warehouse::getCode)
                                .findFirst()
                                .orElse("WH-" + entry.getKey());
                        return code + ": " + entry.getValue();
                    })
                    .reduce((a, b) -> a + " | " + b)
                    .orElse("No stock records found");
            throw new InsufficientInventoryException(
                    "No single warehouse has sufficient inventory for all requested items. " + details);
        }

        BigDecimal minDistance = eligibleWarehouses.stream()
                .map(Warehouse::getDistanceKm)
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        BigDecimal maxDistance = eligibleWarehouses.stream()
                .map(Warehouse::getDistanceKm)
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);

        BigDecimal minCost = eligibleWarehouses.stream()
                .map(Warehouse::getFulfilmentCost)
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        BigDecimal maxCost = eligibleWarehouses.stream()
                .map(Warehouse::getFulfilmentCost)
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);

        BigDecimal distanceWeight = allocationProperties.getDistanceWeight();
        BigDecimal costWeight = allocationProperties.getCostWeight();
        BigDecimal weightSum = distanceWeight.add(costWeight);

        List<AllocationCandidateDto> scoredEligible = new ArrayList<>();
        for (Warehouse warehouse : eligibleWarehouses) {
            BigDecimal normDistance = normalize(warehouse.getDistanceKm(), minDistance, maxDistance);
            BigDecimal normCost = normalize(warehouse.getFulfilmentCost(), minCost, maxCost);

            BigDecimal rawScore = distanceWeight.multiply(normDistance)
                    .add(costWeight.multiply(normCost))
                    .divide(weightSum, SCALE, RoundingMode.HALF_UP);

            scoredEligible.add(new AllocationCandidateDto(
                    warehouse.getId(),
                    warehouse.getCode(),
                    warehouse.getName(),
                    warehouse.getCity(),
                    warehouse.getDistanceKm(),
                    warehouse.getFulfilmentCost(),
                    true,
                    normDistance,
                    normCost,
                    rawScore,
                    "Eligible - has sufficient stock for all requested items"
            ));
        }

        // Lower score wins. Deterministic tie-breakers: lower cost, shorter distance, warehouse code.
        scoredEligible.sort(Comparator
                .comparing(AllocationCandidateDto::score)
                .thenComparing(AllocationCandidateDto::fulfilmentCost)
                .thenComparing(AllocationCandidateDto::distanceKm)
                .thenComparing(AllocationCandidateDto::warehouseCode));

        AllocationCandidateDto winner = scoredEligible.get(0);

        List<AllocationCandidateDto> allCandidates = new ArrayList<>(scoredEligible);
        for (Warehouse warehouse : activeWarehouses) {
            if (ineligibleReasons.containsKey(warehouse.getId())) {
                allCandidates.add(new AllocationCandidateDto(
                        warehouse.getId(),
                        warehouse.getCode(),
                        warehouse.getName(),
                        warehouse.getCity(),
                        warehouse.getDistanceKm(),
                        warehouse.getFulfilmentCost(),
                        false,
                        null,
                        null,
                        null,
                        ineligibleReasons.get(warehouse.getId())
                ));
            }
        }

        String reasoning = buildReasoning(activeWarehouses.size(), scoredEligible, winner, ineligibleReasons,
                activeWarehouses, distanceWeight, costWeight);

        return new AllocationResultDto(
                winner.warehouseId(),
                winner.warehouseCode(),
                winner.warehouseName(),
                winner.score(),
                distanceWeight,
                costWeight,
                reasoning,
                allCandidates
        );
    }

    /**
     * Merges duplicate product IDs in a single request and sorts keys by productId
     * so downstream pessimistic locks are always acquired in a consistent order (deadlock prevention).
     */
    public Map<Long, Integer> consolidateQuantities(List<OrderItemRequest> items) {
        Map<Long, Integer> consolidated = new TreeMap<>();
        for (OrderItemRequest item : items) {
            consolidated.merge(item.productId(), item.quantity(), Integer::sum);
        }
        return consolidated;
    }

    public Map<Long, Product> loadProducts(Collection<Long> productIds) {
        List<Product> products = productRepository.findAllById(productIds);
        Map<Long, Product> map = new HashMap<>();
        for (Product product : products) {
            map.put(product.getId(), product);
        }
        for (Long id : productIds) {
            if (!map.containsKey(id)) {
                throw new ResourceNotFoundException("Product not found with id: " + id);
            }
            if (!map.get(id).isActive()) {
                throw new InsufficientInventoryException("Product '" + map.get(id).getSku() + "' is inactive and cannot be ordered");
            }
        }
        return map;
    }

    private BigDecimal normalize(BigDecimal value, BigDecimal min, BigDecimal max) {
        BigDecimal range = max.subtract(min);
        if (range.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        }
        return value.subtract(min).divide(range, SCALE, RoundingMode.HALF_UP);
    }

    private String buildReasoning(int totalEvaluated,
                                  List<AllocationCandidateDto> scoredEligible,
                                  AllocationCandidateDto winner,
                                  Map<Long, String> ineligibleReasons,
                                  List<Warehouse> activeWarehouses,
                                  BigDecimal distanceWeight,
                                  BigDecimal costWeight) {
        StringBuilder sb = new StringBuilder();
        sb.append("Evaluated ").append(totalEvaluated).append(" active warehouse(s); ")
                .append(scoredEligible.size()).append(" eligible with sufficient stock. ")
                .append("Selected ").append(winner.warehouseCode()).append(" (").append(winner.warehouseName()).append(") ")
                .append("with score ").append(winner.score())
                .append(" [distance=").append(winner.distanceKm()).append(" km, ")
                .append("fulfilmentCost=").append(winner.fulfilmentCost())
                .append(", weights: distance=").append(distanceWeight)
                .append(", cost=").append(costWeight).append("].");

        if (scoredEligible.size() > 1) {
            AllocationCandidateDto runnerUp = scoredEligible.get(1);
            sb.append(" Outranked runner-up ").append(runnerUp.warehouseCode())
                    .append(" (score ").append(runnerUp.score())
                    .append(", distance=").append(runnerUp.distanceKm()).append(" km, ")
                    .append("cost=").append(runnerUp.fulfilmentCost()).append(").");
        } else {
            sb.append(" Only eligible warehouse able to fulfil all items.");
        }

        if (!ineligibleReasons.isEmpty()) {
            List<String> excludedSummaries = new ArrayList<>();
            for (Warehouse warehouse : activeWarehouses) {
                String reason = ineligibleReasons.get(warehouse.getId());
                if (reason != null) {
                    excludedSummaries.add(warehouse.getCode() + " (" + reason + ")");
                }
            }
            sb.append(" Excluded: ").append(String.join("; ", excludedSummaries)).append(".");
        }

        return sb.toString();
    }
}
