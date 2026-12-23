package com.fulfilliq.dto;

import com.fulfilliq.entity.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class EnterpriseDtos {

    private EnterpriseDtos() {}

    public record InventoryAdjustmentRequest(
            @NotNull Long warehouseId,
            @NotNull Long productId,
            @NotNull MovementType movementType,
            @NotNull Integer quantityDelta,
            @NotBlank @Size(max = 300) String reason,
            @Size(max = 64) String batchNumber,
            LocalDate expiryDate
    ) {}

    public record InventoryMovementResponse(
            Long id,
            Long warehouseId,
            String warehouseCode,
            Long productId,
            String productSku,
            String productName,
            MovementType movementType,
            int quantityChange,
            int availableBefore,
            int availableAfter,
            int reservedBefore,
            int reservedAfter,
            String reason,
            String referenceType,
            String referenceId,
            String actorEmail,
            Instant createdAt
    ) {
        public static InventoryMovementResponse from(InventoryMovement m) {
            return new InventoryMovementResponse(
                    m.getId(),
                    m.getWarehouse().getId(),
                    m.getWarehouse().getCode(),
                    m.getProduct().getId(),
                    m.getProduct().getSku(),
                    m.getProduct().getName(),
                    m.getMovementType(),
                    m.getQuantityChange(),
                    m.getAvailableBefore(),
                    m.getAvailableAfter(),
                    m.getReservedBefore(),
                    m.getReservedAfter(),
                    m.getReason(),
                    m.getReferenceType(),
                    m.getReferenceId(),
                    m.getActorEmail(),
                    m.getCreatedAt()
            );
        }
    }

    public record CreateTransferRequest(
            @NotNull Long sourceWarehouseId,
            @NotNull Long destinationWarehouseId,
            @NotNull Long productId,
            @NotNull @Min(1) Integer quantity,
            @Size(max = 300) String reason
    ) {}

    public record TransferResponse(
            Long id,
            String transferNumber,
            Long sourceWarehouseId,
            String sourceWarehouseCode,
            String sourceWarehouseName,
            Long destinationWarehouseId,
            String destinationWarehouseCode,
            String destinationWarehouseName,
            Long productId,
            String productSku,
            String productName,
            int quantity,
            TransferStatus status,
            String reason,
            String requestedByEmail,
            String approvedByEmail,
            Instant dispatchedAt,
            Instant receivedAt,
            Instant createdAt
    ) {
        public static TransferResponse from(StockTransfer t) {
            return new TransferResponse(
                    t.getId(),
                    t.getTransferNumber(),
                    t.getSourceWarehouse().getId(),
                    t.getSourceWarehouse().getCode(),
                    t.getSourceWarehouse().getName(),
                    t.getDestinationWarehouse().getId(),
                    t.getDestinationWarehouse().getCode(),
                    t.getDestinationWarehouse().getName(),
                    t.getProduct().getId(),
                    t.getProduct().getSku(),
                    t.getProduct().getName(),
                    t.getQuantity(),
                    t.getStatus(),
                    t.getReason(),
                    t.getRequestedByEmail(),
                    t.getApprovedByEmail(),
                    t.getDispatchedAt(),
                    t.getReceivedAt(),
                    t.getCreatedAt()
            );
        }
    }

    public record DispatchOrderRequest(
            @NotBlank @Size(max = 80) String carrier,
            @Size(max = 64) String trackingReference,
            LocalDate estimatedDeliveryDate,
            @Size(max = 300) String note
    ) {}

    public record UpdateShipmentStatusRequest(
            @NotNull ShipmentStatus status,
            LocalDate actualDeliveryDate,
            @Size(max = 300) String note
    ) {}

    public record ShipmentResponse(
            Long id,
            Long orderId,
            String orderNumber,
            String customerName,
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            String trackingReference,
            String carrier,
            ShipmentStatus status,
            LocalDate estimatedDeliveryDate,
            LocalDate actualDeliveryDate,
            Instant dispatchedAt,
            String lastUpdateNote,
            Instant updatedAt
    ) {
        public static ShipmentResponse from(Shipment s) {
            return new ShipmentResponse(
                    s.getId(),
                    s.getOrder().getId(),
                    s.getOrder().getOrderNumber(),
                    s.getOrder().getCustomerName(),
                    s.getWarehouse().getId(),
                    s.getWarehouse().getCode(),
                    s.getWarehouse().getName(),
                    s.getTrackingReference(),
                    s.getCarrier(),
                    s.getStatus(),
                    s.getEstimatedDeliveryDate(),
                    s.getActualDeliveryDate(),
                    s.getDispatchedAt(),
                    s.getLastUpdateNote(),
                    s.getUpdatedAt()
            );
        }
    }

    public record ReturnRequest(@NotBlank @Size(max = 400) String reason) {}

    public record ProcessReturnRequest(
            @NotNull Boolean approve,
            @Size(max = 300) String note
    ) {}

    public record OrderAllocationDto(
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            Long productId,
            String productSku,
            int quantity,
            BigDecimal allocationScore,
            BigDecimal fulfilmentCost,
            String reason
    ) {
        public static OrderAllocationDto from(OrderAllocation a) {
            return new OrderAllocationDto(
                    a.getWarehouse().getId(),
                    a.getWarehouse().getCode(),
                    a.getWarehouse().getName(),
                    a.getProduct().getId(),
                    a.getProduct().getSku(),
                    a.getQuantity(),
                    a.getAllocationScore(),
                    a.getFulfilmentCost(),
                    a.getReason()
            );
        }
    }

    public record ForecastItemDto(
            Long productId,
            String sku,
            String productName,
            String category,
            int totalAvailable,
            int totalReserved,
            int totalIncoming,
            int historicalUnitsSold,
            BigDecimal avgDailyDemand,
            int projectedNext30Days,
            int reorderPoint,
            int safetyStock,
            int recommendedReplenishmentQty,
            String riskLevel,
            String dataBasis,
            String recommendation,
            String suggestedTransfer
    ) {}

    public record AnalyticsSummaryDto(
            long totalOrders,
            long fulfilledOrders,
            long cancelledOrders,
            long activeShipments,
            long delayedShipments,
            long pendingTransfers,
            long returnRequests,
            BigDecimal fulfilmentRatePercent,
            BigDecimal cancellationRatePercent,
            BigDecimal avgFulfilmentHours,
            BigDecimal totalRevenue,
            BigDecimal avgOrderValue,
            int totalStockAvailable,
            int totalStockReserved,
            int totalStockDamaged,
            int totalStockIncoming,
            int lowStockCount,
            int stockoutCount,
            BigDecimal inventoryTurnoverEstimate,
            List<WarehousePerformanceDto> warehousePerformance,
            List<CategoryStockDto> categoryBreakdown
    ) {}

    public record WarehousePerformanceDto(
            Long warehouseId,
            String code,
            String name,
            String city,
            String status,
            int capacityUnits,
            int unitsStored,
            BigDecimal utilisationPercent,
            long ordersHandled,
            long delayedShipments,
            BigDecimal fulfilmentCost
    ) {}

    public record CategoryStockDto(
            String category,
            int availableUnits,
            int reservedUnits,
            long productCount
    ) {}
}
