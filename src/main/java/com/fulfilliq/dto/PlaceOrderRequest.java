package com.fulfilliq.dto;

import com.fulfilliq.entity.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record PlaceOrderRequest(
        @NotBlank(message = "Customer name is required")
        @Size(max = 120, message = "Customer name must not exceed 120 characters")
        String customerName,

        @NotBlank(message = "Customer email is required")
        @Email(message = "Customer email must be a valid email address")
        @Size(max = 150, message = "Customer email must not exceed 150 characters")
        String customerEmail,

        @NotBlank(message = "Shipping address is required")
        @Size(max = 300, message = "Shipping address must not exceed 300 characters")
        String shippingAddress,

        @NotEmpty(message = "Order must contain at least one item")
        @Valid
        List<OrderItemRequest> items,

        PaymentMethod paymentMethod
) {
    public PlaceOrderRequest(String customerName, String customerEmail, String shippingAddress,
                             List<OrderItemRequest> items) {
        this(customerName, customerEmail, shippingAddress, items, PaymentMethod.CASH_ON_DELIVERY);
    }
}
