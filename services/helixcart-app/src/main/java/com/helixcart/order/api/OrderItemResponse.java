package com.helixcart.order.api;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * API representation of an order line item.
 */
@Schema(description = "Order line item response")
public record OrderItemResponse(
        UUID id,
        UUID productId,
        String sku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal totalPrice,
        OffsetDateTime createdAt
) {
}
