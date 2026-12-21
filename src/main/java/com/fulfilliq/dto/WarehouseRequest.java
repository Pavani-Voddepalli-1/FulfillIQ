package com.fulfilliq.dto;

import jakarta.validation.constraints.DecimalMin;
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

        Boolean active
) {
}
