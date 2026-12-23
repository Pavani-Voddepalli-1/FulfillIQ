package com.fulfilliq.dto;

import java.math.BigDecimal;

public record AllocationCandidateDto(
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        String city,
        BigDecimal distanceKm,
        BigDecimal fulfilmentCost,
        BigDecimal utilisationPercent,
        BigDecimal avgFulfilmentHours,
        boolean eligible,
        BigDecimal normalizedDistance,
        BigDecimal normalizedCost,
        BigDecimal normalizedCapacity,
        BigDecimal normalizedTime,
        BigDecimal score,
        String note
) {
    public AllocationCandidateDto(Long warehouseId, String warehouseCode, String warehouseName, String city,
                                  BigDecimal distanceKm, BigDecimal fulfilmentCost, boolean eligible,
                                  BigDecimal normalizedDistance, BigDecimal normalizedCost,
                                  BigDecimal score, String note) {
        this(warehouseId, warehouseCode, warehouseName, city, distanceKm, fulfilmentCost,
                BigDecimal.ZERO, new BigDecimal("24.00"), eligible,
                normalizedDistance, normalizedCost, BigDecimal.ZERO, BigDecimal.ZERO, score, note);
    }
}
