package com.fulfilliq.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AllocationPreviewRequest(
        @NotEmpty(message = "At least one item is required for allocation preview")
        @Valid
        List<OrderItemRequest> items
) {
}
