package com.fulfilliq.dto;

import com.fulfilliq.entity.Order;
import com.fulfilliq.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        String orderNumber,
        String customerName,
        String customerEmail,
        String shippingAddress,
        OrderStatus status,
        Long allocatedWarehouseId,
        String allocatedWarehouseCode,
        String allocatedWarehouseName,
        BigDecimal itemsTotal,
        BigDecimal fulfilmentCost,
        BigDecimal totalAmount,
        BigDecimal allocationScore,
        String allocationReasoning,
        String cancellationReason,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant updatedAt,
        Instant cancelledAt
) {
    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getShippingAddress(),
                order.getStatus(),
                order.getAllocatedWarehouse().getId(),
                order.getAllocatedWarehouse().getCode(),
                order.getAllocatedWarehouse().getName(),
                order.getItemsTotal(),
                order.getFulfilmentCost(),
                order.getTotalAmount(),
                order.getAllocationScore(),
                order.getAllocationReasoning(),
                order.getCancellationReason(),
                order.getItems().stream().map(OrderItemResponse::from).toList(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getCancelledAt()
        );
    }
}
