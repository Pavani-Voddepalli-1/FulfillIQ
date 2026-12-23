package com.fulfilliq.dto;

import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.entity.WarehouseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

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
        WarehouseStatus status,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        int capacityUnits,
        String operatingHours,
        String serviceAreas,
        BigDecimal avgFulfilmentHours,
        String imageUrl,
        List<String> galleryUrls,
        Instant createdAt,
        Instant updatedAt
) {
    public static WarehouseResponse from(Warehouse w) {
        List<String> gallery = w.getGalleryUrls() == null || w.getGalleryUrls().isBlank()
                ? List.of()
                : Arrays.stream(w.getGalleryUrls().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
        return new WarehouseResponse(
                w.getId(),
                w.getCode(),
                w.getName(),
                w.getCity(),
                w.getState(),
                w.getCountry(),
                w.getDistanceKm(),
                w.getFulfilmentCost(),
                w.isActive(),
                w.getStatus(),
                w.getAddress(),
                w.getLatitude(),
                w.getLongitude(),
                w.getCapacityUnits(),
                w.getOperatingHours(),
                w.getServiceAreas(),
                w.getAvgFulfilmentHours(),
                w.getImageUrl(),
                gallery,
                w.getCreatedAt(),
                w.getUpdatedAt()
        );
    }
}
