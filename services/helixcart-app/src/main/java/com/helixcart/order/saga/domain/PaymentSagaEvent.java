package com.helixcart.order.saga.domain;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Outcome event payload emitted on {@code helixcart.payment.events} by the payment saga step.
 */
public record PaymentSagaEvent(
        UUID eventId,
        String eventType,
        String correlationId,
        UUID orderId,
        UUID customerId,
        BigDecimal amount,
        String currency,
        String paymentReference,
        String reason) {
}
