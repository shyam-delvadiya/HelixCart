package com.helixcart.order.saga.application;

import com.helixcart.common.events.application.IdempotencyGuard;
import com.helixcart.common.events.application.OutboxEventWriter;
import com.helixcart.order.saga.domain.OrderSagaConstants;
import com.helixcart.order.saga.domain.OrderSagaEvent;
import com.helixcart.order.saga.domain.PaymentAuthorizationResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Payment step of the choreography-based Order Saga.
 *
 * <p>Claims {@code order.created.v1} idempotently, authorizes payment via
 * {@link PaymentAuthorizationPort}, and writes {@code payment.authorized.v1} or
 * {@code payment.failed.v1} to the transactional outbox within the same transaction.
 */
@Service
public class PaymentSagaHandler {

    private static final Logger log = LoggerFactory.getLogger(PaymentSagaHandler.class);

    private final IdempotencyGuard idempotencyGuard;
    private final PaymentAuthorizationPort paymentAuthorizationPort;
    private final OutboxEventWriter outboxEventWriter;

    public PaymentSagaHandler(
            IdempotencyGuard idempotencyGuard,
            PaymentAuthorizationPort paymentAuthorizationPort,
            OutboxEventWriter outboxEventWriter) {
        this.idempotencyGuard = idempotencyGuard;
        this.paymentAuthorizationPort = paymentAuthorizationPort;
        this.outboxEventWriter = outboxEventWriter;
    }

    /**
     * Processes an {@code order.created.v1} event.
     *
     * @return {@code true} if the event was processed, {@code false} if skipped as irrelevant or duplicate
     */
    @Transactional
    public boolean handleOrderEvent(OrderSagaEvent event) {
        if (event == null || !OrderSagaConstants.ORDER_CREATED.equals(event.eventType())) {
            return false;
        }

        if (!idempotencyGuard.tryClaim(
                event.eventId(),
                OrderSagaConstants.PAYMENT_CONSUMER_GROUP,
                event.eventType())) {
            log.debug("Skipping duplicate event {} for consumer group {}",
                    event.eventId(), OrderSagaConstants.PAYMENT_CONSUMER_GROUP);
            return false;
        }

        PaymentAuthorizationResult result = paymentAuthorizationPort.authorize(
                event.orderId(),
                event.customerId(),
                event.totalAmount(),
                event.currency());

        String outcomeEventType = result.authorized()
                ? OrderSagaConstants.PAYMENT_AUTHORIZED
                : OrderSagaConstants.PAYMENT_FAILED;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", event.orderId());
        payload.put("customerId", event.customerId());
        payload.put("amount", event.totalAmount());
        payload.put("currency", event.currency());
        if (result.authorized()) {
            payload.put("paymentReference", result.paymentReference());
        } else {
            payload.put("reason", result.failureReason());
        }

        outboxEventWriter.recordEvent(
                OrderSagaConstants.PAYMENT_AGGREGATE_TYPE,
                event.orderId(),
                outcomeEventType,
                OrderSagaConstants.PAYMENT_PRODUCER,
                payload);

        log.info("Recorded {} for order {} (eventId={})", outcomeEventType, event.orderId(), event.eventId());
        return true;
    }
}
