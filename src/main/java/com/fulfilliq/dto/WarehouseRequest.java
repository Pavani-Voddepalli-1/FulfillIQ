package com.fulfilliq.dto;

import com.fulfilliq.entity.WarehouseStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record WarehouseRequest(
        @NotBlank(message = "Warehouse code is required")
        @Size(max = 32, message = "Warehouse code must not exceed 32 characters")
        String code,

        @NotBlank(message = "Warehouse name is required")
        @Size(max = 120, message = "Warehouse name must not exceed 120 characters")
        String name,

        @NotBlank(message = "City is required")
        @Size(max = 80, message = "City must not exceed 80 characters")
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 80, message = "State must not exceed 80 characters")
        String state,

        @NotBlank(message = "Country is required")
        @Size(max = 80, message = "Country must not exceed 80 characters")
        String country,

        @NotNull(message = "Distance in km is required")
        @DecimalMin(value = "0.0", message = "Distance must be zero or positive")
        BigDecimal distanceKm,

        @NotNull(message = "Fulfilment cost is required")
        @DecimalMin(value = "0.0", message = "Fulfilment cost must be zero or positive")
        BigDecimal fulfilmentCost,

        Boolean active,

        @Size(max = 300) String address,
        BigDecimal latitude,
        BigDecimal longitude,
        @Min(value = 1, message = "Capacity must be at least 1 unit") Integer capacityUnits,
        WarehouseStatus status,
        @Size(max = 120) String operatingHours,
        @Size(max = 300) String serviceAreas,
        @DecimalMin(value = "0.5") BigDecimal avgFulfilmentHours,
        @Size(max = 500) String imageUrl,
        @Size(max = 1500) String galleryUrls
) {
    /** Backwards-compatible constructor for existing callers/tests. */
    public WarehouseRequest(String code, String name, String city, String state, String country,
                            BigDecimal distanceKm, BigDecimal fulfilmentCost, Boolean active) {
        this(code, name, city, state, country, distanceKm, fulfilmentCost, active,
                null, null, null, null, null, null, null, null, null, null);
    }
}
