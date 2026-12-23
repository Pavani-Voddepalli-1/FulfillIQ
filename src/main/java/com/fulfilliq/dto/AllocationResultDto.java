package com.fulfilliq.dto;

import java.math.BigDecimal;
import java.util.List;

public record AllocationResultDto(
        Long selectedWarehouseId,
        String selectedWarehouseCode,
        String selectedWarehouseName,
        BigDecimal selectedScore,
        BigDecimal distanceWeight,
        BigDecimal costWeight,
        BigDecimal capacityWeight,
        BigDecimal timeWeight,
        boolean splitFulfilment,
        String reasoning,
        List<AllocationCandidateDto> candidates,
        List<SplitAllocationLineDto> splitPlan
) {
    public record SplitAllocationLineDto(
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            Long productId,
            String productSku,
            int quantity,
            BigDecimal score,
            BigDecimal fulfilmentCost,
            String reason
    ) {}
}
