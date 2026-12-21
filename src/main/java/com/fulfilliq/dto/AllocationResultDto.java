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
        String reasoning,
        List<AllocationCandidateDto> candidates
) {
}
