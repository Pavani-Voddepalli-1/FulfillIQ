package com.fulfilliq.dto;

import com.fulfilliq.entity.Inventory;

import java.time.Instant;

public record InventoryResponse(
        Long id,
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        Long productId,
        String productSku,
        String productName,
        int quantityAvailable,
        int quantityReserved,
        Instant updatedAt
) {
    public static InventoryResponse from(Inventory inventory) {
        return new InventoryResponse(
                inventory.getId(),
                inventory.getWarehouse().getId(),
                inventory.getWarehouse().getCode(),
                inventory.getWarehouse().getName(),
                inventory.getProduct().getId(),
                inventory.getProduct().getSku(),
                inventory.getProduct().getName(),
                inventory.getQuantityAvailable(),
                inventory.getQuantityReserved(),
                inventory.getUpdatedAt()
        );
    }
}
