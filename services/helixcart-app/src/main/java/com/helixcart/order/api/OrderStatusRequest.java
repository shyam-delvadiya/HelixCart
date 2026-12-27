package com.helixcart.order.api;

import com.helixcart.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for transitioning an order status.
 */
@Schema(description = "Order status transition request")
public record OrderStatusRequest(
        @NotNull(message = "Order status is required")
        OrderStatus status
) {
}
