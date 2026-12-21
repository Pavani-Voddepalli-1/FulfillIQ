package com.fulfilliq.dto;

import java.math.BigDecimal;

public record AllocationCandidateDto(
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        String city,
        BigDecimal distanceKm,
        BigDecimal fulfilmentCost,
        boolean eligible,
        BigDecimal normalizedDistance,
        BigDecimal normalizedCost,
        BigDecimal score,
        String note
) {
}
