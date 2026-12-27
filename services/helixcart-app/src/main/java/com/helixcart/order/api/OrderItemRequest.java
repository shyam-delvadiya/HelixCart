package com.helixcart.order.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Request item payload for placing an order.
 */
@Schema(description = "Order line item request")
public record OrderItemRequest(
        @NotNull(message = "Product id is required")
        UUID productId,

        @Min(value = 1, message = "Quantity must be at least 1")
        int quantity
) {
}
