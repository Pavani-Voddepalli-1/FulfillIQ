package com.fulfilliq.dto;

import com.fulfilliq.entity.Inventory;

import java.time.Instant;
import java.time.LocalDate;

public record InventoryResponse(
        Long id,
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        Long productId,
        String productSku,
        String productName,
        String productCategory,
        int reorderPoint,
        int safetyStock,
        int quantityAvailable,
        int quantityReserved,
        int quantityDamaged,
        int quantityIncoming,
        String batchNumber,
        LocalDate expiryDate,
        Instant updatedAt
) {
    public static InventoryResponse from(Inventory inv) {
        return new InventoryResponse(
                inv.getId(),
                inv.getWarehouse().getId(),
                inv.getWarehouse().getCode(),
                inv.getWarehouse().getName(),
                inv.getProduct().getId(),
                inv.getProduct().getSku(),
                inv.getProduct().getName(),
                inv.getProduct().getCategory(),
                inv.getProduct().getReorderPoint(),
                inv.getProduct().getSafetyStock(),
                inv.getQuantityAvailable(),
                inv.getQuantityReserved(),
                inv.getQuantityDamaged(),
                inv.getQuantityIncoming(),
                inv.getBatchNumber(),
                inv.getExpiryDate(),
                inv.getUpdatedAt()
        );
    }
}
