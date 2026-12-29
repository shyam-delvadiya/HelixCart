package com.helixcart.order.saga.infrastructure;

import com.helixcart.config.CorrelationIdFilter;
import com.helixcart.order.saga.application.DeadLetterPublisher;
import com.helixcart.order.saga.application.OrderNotificationHandler;
import com.helixcart.order.saga.application.OrderSagaCoordinator;
import com.helixcart.order.saga.application.PaymentSagaHandler;
import com.helixcart.order.saga.domain.OrderSagaConstants;
import com.helixcart.order.saga.domain.OrderSagaEvent;
import com.helixcart.order.saga.domain.PaymentSagaEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Kafka listener entrypoints for the three independent Order Saga consumer groups.
 *
 * <p>Activated only when {@code helixcart.events.kafka.enabled=true} so local
 * development and CI tests without Kafka boot cleanly.
 */
@Component
@ConditionalOnProperty(name = "helixcart.events.kafka.enabled", havingValue = "true")
public class OrderSagaKafkaListeners {

    private static final Logger log = LoggerFactory.getLogger(OrderSagaKafkaListeners.class);

    private final SagaEventParser parser;
    private final PaymentSagaHandler paymentSagaHandler;
    private final OrderSagaCoordinator orderSagaCoordinator;
    private final OrderNotificationHandler orderNotificationHandler;
    private final DeadLetterPublisher deadLetterPublisher;

    public OrderSagaKafkaListeners(
            SagaEventParser parser,
            PaymentSagaHandler paymentSagaHandler,
            OrderSagaCoordinator orderSagaCoordinator,
            OrderNotificationHandler orderNotificationHandler,
            DeadLetterPublisher deadLetterPublisher) {
        this.parser = parser;
        this.paymentSagaHandler = paymentSagaHandler;
        this.orderSagaCoordinator = orderSagaCoordinator;
        this.orderNotificationHandler = orderNotificationHandler;
        this.deadLetterPublisher = deadLetterPublisher;
    }

    @KafkaListener(
            topics = "${helixcart.events.kafka.topic-prefix:helixcart}.order.events",
            groupId = OrderSagaConstants.PAYMENT_CONSUMER_GROUP)
    public void onOrderEventForPayment(ConsumerRecord<String, String> record) {
        String correlationId = resolveCorrelationId(record);
        MDC.put(CorrelationIdFilter.MDC_CORRELATION_ID_KEY, correlationId);
        try {
            OrderSagaEvent event = parser.parseOrderEvent(record.value());
            setEventCorrelationId(event.correlationId());
            paymentSagaHandler.handleOrderEvent(event);
        } catch (RuntimeException ex) {
            routeToDlq(record, OrderSagaConstants.PAYMENT_CONSUMER_GROUP, MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID_KEY), ex);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_CORRELATION_ID_KEY);
        }
    }

    @KafkaListener(
            topics = "${helixcart.events.kafka.topic-prefix:helixcart}.payment.events",
            groupId = OrderSagaConstants.COORDINATOR_CONSUMER_GROUP)
    public void onPaymentEventForOrder(ConsumerRecord<String, String> record) {
        String correlationId = resolveCorrelationId(record);
        MDC.put(CorrelationIdFilter.MDC_CORRELATION_ID_KEY, correlationId);
        try {
            PaymentSagaEvent event = parser.parsePaymentEvent(record.value());
            setEventCorrelationId(event.correlationId());
            orderSagaCoordinator.handlePaymentEvent(event);
        } catch (RuntimeException ex) {
            routeToDlq(record, OrderSagaConstants.COORDINATOR_CONSUMER_GROUP, MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID_KEY), ex);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_CORRELATION_ID_KEY);
        }
    }

    @KafkaListener(
            topics = "${helixcart.events.kafka.topic-prefix:helixcart}.order.events",
            groupId = OrderSagaConstants.NOTIFICATION_CONSUMER_GROUP)
    public void onOrderEventForNotification(ConsumerRecord<String, String> record) {
        String correlationId = resolveCorrelationId(record);
        MDC.put(CorrelationIdFilter.MDC_CORRELATION_ID_KEY, correlationId);
        try {
            OrderSagaEvent event = parser.parseOrderEvent(record.value());
            setEventCorrelationId(event.correlationId());
            orderNotificationHandler.handleOrderEvent(event);
        } catch (RuntimeException ex) {
            routeToDlq(record, OrderSagaConstants.NOTIFICATION_CONSUMER_GROUP, MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID_KEY), ex);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_CORRELATION_ID_KEY);
        }
    }

    private void routeToDlq(ConsumerRecord<String, String> record, String consumerGroup, String correlationId, RuntimeException ex) {
        String reason = ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage());
        log.error("Failed to process Kafka record on topic {} for group {}: {}",
                record.topic(), consumerGroup, reason);
        deadLetterPublisher.publish(
                record.topic(),
                consumerGroup,
                record.key(),
                record.value(),
                correlationId,
                reason);
    }

    private String resolveCorrelationId(ConsumerRecord<String, String> record) {
        Header header = record.headers().lastHeader(CorrelationIdFilter.CORRELATION_ID_HEADER);
        if (header != null && header.value() != null) {
            String value = new String(header.value(), StandardCharsets.UTF_8);
            if (!value.isBlank()) {
                return value;
            }
        }
        return UUID.randomUUID().toString();
    }

    private void setEventCorrelationId(String eventCorrelationId) {
        if (eventCorrelationId != null && !eventCorrelationId.isBlank()) {
            MDC.put(CorrelationIdFilter.MDC_CORRELATION_ID_KEY, eventCorrelationId);
        }
    }
}
