package com.helixcart.order.saga.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Typed representation of an {@code order.*.v1} event payload consumed by the Order Saga.
 */
public record OrderSagaEvent(
        UUID eventId,
        String eventType,
        String correlationId,
        UUID orderId,
        String orderNumber,
        UUID customerId,
        String status,
        BigDecimal totalAmount,
        String currency) {
}
