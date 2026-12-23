package com.fulfilliq.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank(message = "SKU is required")
        @Size(max = 64, message = "SKU must not exceed 64 characters")
        String sku,

        @NotBlank(message = "Product name is required")
        @Size(max = 150, message = "Product name must not exceed 150 characters")
        String name,

        @Size(max = 500, message = "Description must not exceed 500 characters")
        String description,

        @NotNull(message = "Unit price is required")
        @DecimalMin(value = "0.01", message = "Unit price must be greater than zero")
        BigDecimal unitPrice,

        Boolean active,

        @Size(max = 80) String category,
        @Size(max = 500) String imageUrl,
        @Min(0) Integer reorderPoint,
        @Min(0) Integer safetyStock,
        @Min(1) Integer leadTimeDays
) {
    public ProductRequest(String sku, String name, String description, BigDecimal unitPrice, Boolean active) {
        this(sku, name, description, unitPrice, active, null, null, null, null, null);
    }
}
