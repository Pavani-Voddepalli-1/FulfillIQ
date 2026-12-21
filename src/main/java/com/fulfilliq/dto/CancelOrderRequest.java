package com.fulfilliq.dto;

import jakarta.validation.constraints.Size;

public record CancelOrderRequest(
        @Size(max = 300, message = "Cancellation reason must not exceed 300 characters")
        String reason
) {
}
