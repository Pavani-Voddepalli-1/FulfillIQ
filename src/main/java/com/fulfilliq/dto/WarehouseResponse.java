package com.fulfilliq.dto;

import com.fulfilliq.entity.Warehouse;

import java.math.BigDecimal;
import java.time.Instant;

public record WarehouseResponse(
        Long id,
        String code,
        String name,
        String city,
        String state,
        String country,
        BigDecimal distanceKm,
        BigDecimal fulfilmentCost,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
    public static WarehouseResponse from(Warehouse warehouse) {
        return new WarehouseResponse(
                warehouse.getId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getCity(),
                warehouse.getState(),
                warehouse.getCountry(),
                warehouse.getDistanceKm(),
                warehouse.getFulfilmentCost(),
                warehouse.isActive(),
                warehouse.getCreatedAt(),
                warehouse.getUpdatedAt()
        );
    }
}
