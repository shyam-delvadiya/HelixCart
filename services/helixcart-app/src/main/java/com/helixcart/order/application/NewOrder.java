package com.helixcart.order.application;

import com.helixcart.order.domain.OrderStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Persistence payload for a validated, price-snapshotted order.
 */
public record NewOrder(
        String orderNumber,
        UUID customerId,
        OrderStatus status,
        BigDecimal totalAmount,
        String currency,
        String notes,
        List<ResolvedOrderItem> items
) {
}
