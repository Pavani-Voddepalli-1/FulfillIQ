package com.fulfilliq.dto;

import com.fulfilliq.entity.Product;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id,
        String sku,
        String name,
        String description,
        BigDecimal unitPrice,
        boolean active,
        String category,
        String imageUrl,
        int reorderPoint,
        int safetyStock,
        int leadTimeDays,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProductResponse from(Product p) {
        return new ProductResponse(
                p.getId(),
                p.getSku(),
                p.getName(),
                p.getDescription(),
                p.getUnitPrice(),
                p.isActive(),
                p.getCategory(),
                p.getImageUrl(),
                p.getReorderPoint(),
                p.getSafetyStock(),
                p.getLeadTimeDays(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
