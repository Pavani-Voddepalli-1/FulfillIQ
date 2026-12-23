package com.fulfilliq.service;

import com.fulfilliq.config.AllocationProperties;
import com.fulfilliq.dto.AllocationCandidateDto;
import com.fulfilliq.dto.AllocationResultDto;
import com.fulfilliq.dto.AllocationResultDto.SplitAllocationLineDto;
import com.fulfilliq.dto.OrderItemRequest;
import com.fulfilliq.entity.Product;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.entity.WarehouseStatus;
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
 * Multi-factor explainable warehouse allocation engine.
 * Evaluates stock availability, distance, fulfilment cost, warehouse capacity utilisation,
 * operational status, and average fulfilment time. Supports split fulfilment across
 * multiple warehouses when no single warehouse holds every requested unit.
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

    @Transactional(readOnly = true)
    public AllocationResultDto evaluateWarehouses(Map<Long, Integer> requestedQuantities,
                                                  Map<Long, Product> productsById,
                                                  Set<Long> excludedWarehouseIds) {
        List<Warehouse> activeWarehouses = warehouseRepository.findByActiveTrueOrderByCodeAsc().stream()
                .filter(w -> w.getStatus() == null || w.getStatus() == WarehouseStatus.ACTIVE)
                .filter(w -> !excludedWarehouseIds.contains(w.getId()))
                .toList();

        if (activeWarehouses.isEmpty()) {
            throw new InsufficientInventoryException(
                    "No active operational warehouses are available to fulfil this order.");
        }

        List<Long> warehouseIds = activeWarehouses.stream().map(Warehouse::getId).toList();
        List<InventoryRepository.StockSnapshot> stockSnapshots = inventoryRepository.findStockSnapshots(
                warehouseIds, requestedQuantities.keySet());

        Map<Long, Map<Long, Integer>> stockByWarehouse = new HashMap<>();
        Map<Long, Integer> totalUnitsByWarehouse = new HashMap<>();
        for (InventoryRepository.StockSnapshot snap : stockSnapshots) {
            stockByWarehouse
                    .computeIfAbsent(snap.getWarehouseId(), ignored -> new HashMap<>())
                    .put(snap.getProductId(), snap.getQuantityAvailable());
            totalUnitsByWarehouse.merge(snap.getWarehouseId(), snap.getQuantityAvailable(), Integer::sum);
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

        BigDecimal dw = allocationProperties.getDistanceWeight();
        BigDecimal cw = allocationProperties.getCostWeight();
        BigDecimal capW = allocationProperties.getCapacityWeight();
        BigDecimal tw = allocationProperties.getTimeWeight();
        BigDecimal weightSum = dw.add(cw).add(capW).add(tw);

        // If NO single warehouse can fulfil all items, attempt multi-warehouse split fulfilment
        if (eligibleWarehouses.isEmpty()) {
            if (allocationProperties.isAllowSplitFulfilment()) {
                AllocationResultDto split = evaluateSplitFulfilment(
                        activeWarehouses, stockByWarehouse, totalUnitsByWarehouse,
                        requestedQuantities, productsById, ineligibleReasons, dw, cw, capW, tw, weightSum);
                if (split != null) {
                    return split;
                }
            }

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

        // Single-warehouse multi-factor scoring
        BigDecimal minDist = eligibleWarehouses.stream().map(Warehouse::getDistanceKm).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxDist = eligibleWarehouses.stream().map(Warehouse::getDistanceKm).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal minCost = eligibleWarehouses.stream().map(Warehouse::getFulfilmentCost).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxCost = eligibleWarehouses.stream().map(Warehouse::getFulfilmentCost).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal minTime = eligibleWarehouses.stream().map(this::effectiveHours).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxTime = eligibleWarehouses.stream().map(this::effectiveHours).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);

        Map<Long, BigDecimal> utilisationMap = new HashMap<>();
        for (Warehouse w : activeWarehouses) {
            utilisationMap.put(w.getId(), utilisationPercent(w, totalUnitsByWarehouse.getOrDefault(w.getId(), 0)));
        }
        BigDecimal minUtil = eligibleWarehouses.stream().map(w -> utilisationMap.get(w.getId())).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxUtil = eligibleWarehouses.stream().map(w -> utilisationMap.get(w.getId())).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);

        List<AllocationCandidateDto> scoredEligible = new ArrayList<>();
        for (Warehouse w : eligibleWarehouses) {
            BigDecimal util = utilisationMap.get(w.getId());
            BigDecimal hours = effectiveHours(w);
            BigDecimal normDist = normalize(w.getDistanceKm(), minDist, maxDist);
            BigDecimal normCost = normalize(w.getFulfilmentCost(), minCost, maxCost);
            BigDecimal normCap = normalize(util, minUtil, maxUtil);
            BigDecimal normTime = normalize(hours, minTime, maxTime);

            BigDecimal score = dw.multiply(normDist)
                    .add(cw.multiply(normCost))
                    .add(capW.multiply(normCap))
                    .add(tw.multiply(normTime))
                    .divide(weightSum, SCALE, RoundingMode.HALF_UP);

            scoredEligible.add(new AllocationCandidateDto(
                    w.getId(), w.getCode(), w.getName(), w.getCity(),
                    w.getDistanceKm(), w.getFulfilmentCost(), util, hours,
                    true, normDist, normCost, normCap, normTime, score,
                    "Eligible - full stock available, operational"
            ));
        }

        scoredEligible.sort(Comparator
                .comparing(AllocationCandidateDto::score)
                .thenComparing(AllocationCandidateDto::fulfilmentCost)
                .thenComparing(AllocationCandidateDto::distanceKm)
                .thenComparing(AllocationCandidateDto::warehouseCode));

        AllocationCandidateDto winner = scoredEligible.get(0);
        List<AllocationCandidateDto> allCandidates = new ArrayList<>(scoredEligible);
        for (Warehouse w : activeWarehouses) {
            if (ineligibleReasons.containsKey(w.getId())) {
                allCandidates.add(new AllocationCandidateDto(
                        w.getId(), w.getCode(), w.getName(), w.getCity(),
                        w.getDistanceKm(), w.getFulfilmentCost(),
                        utilisationMap.getOrDefault(w.getId(), BigDecimal.ZERO), effectiveHours(w),
                        false, null, null, null, null, null,
                        ineligibleReasons.get(w.getId())
                ));
            }
        }

        List<SplitAllocationLineDto> singlePlan = requestedQuantities.entrySet().stream()
                .map(e -> new SplitAllocationLineDto(
                        winner.warehouseId(), winner.warehouseCode(), winner.warehouseName(),
                        e.getKey(),
                        productsById.get(e.getKey()) != null ? productsById.get(e.getKey()).getSku() : "SKU-" + e.getKey(),
                        e.getValue(),
                        winner.score(),
                        winner.fulfilmentCost(),
                        "Single-hub optimal allocation"
                ))
                .toList();

        String reasoning = buildReasoning(activeWarehouses.size(), scoredEligible, winner, ineligibleReasons,
                activeWarehouses, dw, cw, capW, tw);

        return new AllocationResultDto(
                winner.warehouseId(), winner.warehouseCode(), winner.warehouseName(), winner.score(),
                dw, cw, capW, tw, false, reasoning, allCandidates, singlePlan
        );
    }

    private AllocationResultDto evaluateSplitFulfilment(
            List<Warehouse> activeWarehouses,
            Map<Long, Map<Long, Integer>> stockByWarehouse,
            Map<Long, Integer> totalUnitsByWarehouse,
            Map<Long, Integer> requestedQuantities,
            Map<Long, Product> productsById,
            Map<Long, String> ineligibleReasons,
            BigDecimal dw, BigDecimal cw, BigDecimal capW, BigDecimal tw, BigDecimal weightSum) {

        // Rank warehouses globally by distance/cost/utilisation/time for split assignment
        BigDecimal minDist = activeWarehouses.stream().map(Warehouse::getDistanceKm).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxDist = activeWarehouses.stream().map(Warehouse::getDistanceKm).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal minCost = activeWarehouses.stream().map(Warehouse::getFulfilmentCost).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxCost = activeWarehouses.stream().map(Warehouse::getFulfilmentCost).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal minTime = activeWarehouses.stream().map(this::effectiveHours).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxTime = activeWarehouses.stream().map(this::effectiveHours).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);

        Map<Long, BigDecimal> scoreByWh = new HashMap<>();
        List<Warehouse> ranked = new ArrayList<>(activeWarehouses);
        for (Warehouse w : ranked) {
            BigDecimal normDist = normalize(w.getDistanceKm(), minDist, maxDist);
            BigDecimal normCost = normalize(w.getFulfilmentCost(), minCost, maxCost);
            BigDecimal normTime = normalize(effectiveHours(w), minTime, maxTime);
            BigDecimal util = utilisationPercent(w, totalUnitsByWarehouse.getOrDefault(w.getId(), 0));
            BigDecimal normCap = util.divide(new BigDecimal("100"), SCALE, RoundingMode.HALF_UP);
            BigDecimal score = dw.multiply(normDist)
                    .add(cw.multiply(normCost))
                    .add(capW.multiply(normCap))
                    .add(tw.multiply(normTime))
                    .divide(weightSum, SCALE, RoundingMode.HALF_UP);
            scoreByWh.put(w.getId(), score);
        }
        ranked.sort(Comparator.comparing(w -> scoreByWh.get(w.getId())));

        // Minimise number of split shipments using greedy set-cover:
        // Repeatedly pick the warehouse that covers the MOST remaining requested units,
        // breaking ties by lowest composite weighted score (distance + cost + capacity + time).
        Map<Long, Integer> remainingByProduct = new LinkedHashMap<>(requestedQuantities);
        Set<Long> usedWhs = new LinkedHashSet<>();
        List<SplitAllocationLineDto> splitPlan = new ArrayList<>();

        while (remainingByProduct.values().stream().anyMatch(q -> q > 0)) {
            Warehouse bestCover = null;
            int bestCoverage = 0;
            BigDecimal bestScore = null;

            for (Warehouse w : ranked) {
                Map<Long, Integer> whStock = stockByWarehouse.getOrDefault(w.getId(), Collections.emptyMap());
                int coverage = 0;
                for (Map.Entry<Long, Integer> req : remainingByProduct.entrySet()) {
                    if (req.getValue() <= 0) continue;
                    int avail = whStock.getOrDefault(req.getKey(), 0);
                    if (usedWhs.contains(w.getId())) continue;
                    coverage += Math.min(avail, req.getValue());
                }
                BigDecimal score = scoreByWh.get(w.getId());
                if (coverage > bestCoverage
                        || (coverage == bestCoverage && coverage > 0 && bestScore != null && score.compareTo(bestScore) < 0)) {
                    bestCover = w;
                    bestCoverage = coverage;
                    bestScore = score;
                }
            }

            if (bestCover == null || bestCoverage <= 0) {
                // Not enough aggregate network stock even when splitting
                return null;
            }

            usedWhs.add(bestCover.getId());
            Map<Long, Integer> whStock = stockByWarehouse.getOrDefault(bestCover.getId(), Collections.emptyMap());
            for (Map.Entry<Long, Integer> req : remainingByProduct.entrySet()) {
                int needed = req.getValue();
                if (needed <= 0) continue;
                int avail = whStock.getOrDefault(req.getKey(), 0);
                if (avail <= 0) continue;
                int take = Math.min(avail, needed);
                String sku = productsById.get(req.getKey()) != null
                        ? productsById.get(req.getKey()).getSku()
                        : "SKU-" + req.getKey();
                splitPlan.add(new SplitAllocationLineDto(
                        bestCover.getId(), bestCover.getCode(), bestCover.getName(),
                        req.getKey(), sku, take,
                        scoreByWh.get(bestCover.getId()), bestCover.getFulfilmentCost(),
                        "Minimal-split allocation covering " + take + " unit(s) of " + sku
                ));
                req.setValue(needed - take);
            }
        }

        // Primary warehouse = warehouse supplying the largest share of units
        Map<Long, Integer> qtyByWh = new HashMap<>();
        for (SplitAllocationLineDto line : splitPlan) {
            qtyByWh.merge(line.warehouseId(), line.quantity(), Integer::sum);
        }
        Long primaryWhId = qtyByWh.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(ranked.get(0).getId());
        Warehouse primaryWh = ranked.stream().filter(w -> w.getId().equals(primaryWhId)).findFirst().orElse(ranked.get(0));

        String splitSummary = splitPlan.stream()
                .map(l -> l.warehouseCode() + " (" + l.quantity() + "× " + l.productSku() + ")")
                .reduce((a, b) -> a + ", " + b)
                .orElse("");

        String reasoning = "No single warehouse held complete stock; FulfillIQ minimised shipments to "
                + usedWhs.size() + " operational warehouse(s): " + splitSummary
                + ". Primary hub set to " + primaryWh.getCode() + " (" + primaryWh.getName() + ").";

        List<AllocationCandidateDto> candidates = new ArrayList<>();
        for (Warehouse w : ranked) {
            BigDecimal util = utilisationPercent(w, totalUnitsByWarehouse.getOrDefault(w.getId(), 0));
            candidates.add(new AllocationCandidateDto(
                    w.getId(), w.getCode(), w.getName(), w.getCity(),
                    w.getDistanceKm(), w.getFulfilmentCost(), util, effectiveHours(w),
                    usedWhs.contains(w.getId()),
                    normalize(w.getDistanceKm(), minDist, maxDist),
                    normalize(w.getFulfilmentCost(), minCost, maxCost),
                    util.divide(new BigDecimal("100"), SCALE, RoundingMode.HALF_UP),
                    normalize(effectiveHours(w), minTime, maxTime),
                    scoreByWh.get(w.getId()),
                    usedWhs.contains(w.getId())
                            ? "Included in split fulfilment plan"
                            : ineligibleReasons.getOrDefault(w.getId(), "Not required for split plan")
            ));
        }

        return new AllocationResultDto(
                primaryWh.getId(), primaryWh.getCode(), primaryWh.getName(), scoreByWh.get(primaryWh.getId()),
                dw, cw, capW, tw, true, reasoning, candidates, splitPlan
        );
    }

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

    private BigDecimal effectiveHours(Warehouse w) {
        return w.getAvgFulfilmentHours() != null ? w.getAvgFulfilmentHours() : new BigDecimal("24.00");
    }

    private BigDecimal utilisationPercent(Warehouse w, int storedUnits) {
        int cap = Math.max(1, w.getCapacityUnits());
        return BigDecimal.valueOf(storedUnits)
                .multiply(new BigDecimal("100"))
                .divide(BigDecimal.valueOf(cap), 2, RoundingMode.HALF_UP)
                .min(new BigDecimal("100.00"));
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
                                  BigDecimal dw, BigDecimal cw, BigDecimal capW, BigDecimal tw) {
        StringBuilder sb = new StringBuilder();
        sb.append("Evaluated ").append(totalEvaluated).append(" active operational warehouse(s); ")
                .append(scoredEligible.size()).append(" eligible with complete stock. ")
                .append("Selected ").append(winner.warehouseCode()).append(" (").append(winner.warehouseName()).append(") ")
                .append("with composite score ").append(winner.score())
                .append(" [distance=").append(winner.distanceKm()).append(" km, ")
                .append("cost=").append(winner.fulfilmentCost())
                .append(", utilisation=").append(winner.utilisationPercent()).append("%, ")
                .append("avgFulfilment=").append(winner.avgFulfilmentHours()).append("h; ")
                .append("weights d=").append(dw).append(", c=").append(cw)
                .append(", cap=").append(capW).append(", t=").append(tw).append("].");

        if (scoredEligible.size() > 1) {
            AllocationCandidateDto runnerUp = scoredEligible.get(1);
            sb.append(" Outranked runner-up ").append(runnerUp.warehouseCode())
                    .append(" (score ").append(runnerUp.score())
                    .append(", distance=").append(runnerUp.distanceKm()).append(" km, ")
                    .append("cost=").append(runnerUp.fulfilmentCost()).append(").");
        } else {
            sb.append(" Only eligible warehouse able to fulfil all items as a single shipment.");
        }

        if (!ineligibleReasons.isEmpty()) {
            List<String> excludedSummaries = new ArrayList<>();
            for (Warehouse w : activeWarehouses) {
                String reason = ineligibleReasons.get(w.getId());
                if (reason != null) {
                    excludedSummaries.add(w.getCode() + " (" + reason + ")");
                }
            }
            sb.append(" Excluded: ").append(String.join("; ", excludedSummaries)).append(".");
        }

        return sb.toString();
    }
}
