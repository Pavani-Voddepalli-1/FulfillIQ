package com.fulfilliq.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record InventoryUpsertRequest(
        @NotNull(message = "Warehouse ID is required")
        Long warehouseId,

        @NotNull(message = "Product ID is required")
        Long productId,

        @NotNull(message = "Available quantity is required")
        @Min(value = 0, message = "Available quantity cannot be negative")
        Integer quantityAvailable
) {
}
