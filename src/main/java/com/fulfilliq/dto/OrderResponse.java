package com.fulfilliq.dto;

import com.fulfilliq.dto.EnterpriseDtos.OrderAllocationDto;
import com.fulfilliq.entity.Order;
import com.fulfilliq.entity.OrderStatus;
import com.fulfilliq.entity.PaymentMethod;
import com.fulfilliq.entity.PaymentStatus;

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
        boolean splitFulfilment,
        BigDecimal itemsTotal,
        BigDecimal fulfilmentCost,
        BigDecimal totalAmount,
        BigDecimal allocationScore,
        String allocationReasoning,
        String cancellationReason,
        String returnReason,
        String returnStatus,
        String refundStatus,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        String paymentReference,
        List<OrderItemResponse> items,
        List<OrderAllocationDto> allocations,
        Instant createdAt,
        Instant updatedAt,
        Instant pickingStartedAt,
        Instant packedAt,
        Instant dispatchedAt,
        Instant deliveredAt,
        Instant cancelledAt,
        Instant returnRequestedAt
) {
    public static OrderResponse from(Order order) {
        return from(order, List.of());
    }

    public static OrderResponse from(Order order, List<OrderAllocationDto> allocations) {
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
                order.isSplitFulfilment(),
                order.getItemsTotal(),
                order.getFulfilmentCost(),
                order.getTotalAmount(),
                order.getAllocationScore(),
                order.getAllocationReasoning(),
                order.getCancellationReason(),
                order.getReturnReason(),
                order.getReturnStatus(),
                order.getRefundStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getPaymentReference(),
                order.getItems().stream().map(OrderItemResponse::from).toList(),
                allocations,
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getPickingStartedAt(),
                order.getPackedAt(),
                order.getDispatchedAt(),
                order.getDeliveredAt(),
                order.getCancelledAt(),
                order.getReturnRequestedAt()
        );
    }
}
