package com.helixcart.order.saga.infrastructure;

import com.helixcart.config.CorrelationIdFilter;
import com.helixcart.order.saga.application.DeadLetterPublisher;
import com.helixcart.order.saga.application.OrderNotificationHandler;
import com.helixcart.order.saga.application.OrderSagaCoordinator;
import com.helixcart.order.saga.application.PaymentSagaHandler;
import com.helixcart.order.saga.domain.OrderSagaConstants;
import com.helixcart.order.saga.domain.OrderSagaEvent;
import com.helixcart.order.saga.domain.PaymentAuthorizationResult;
import com.helixcart.order.saga.domain.PaymentSagaEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class SagaEventParserAndListenerTest {

    private final SagaEventParser parser = new SagaEventParser(JsonMapper.builder().build());

    @Mock
    private PaymentSagaHandler paymentSagaHandler;

    @Mock
    private OrderSagaCoordinator orderSagaCoordinator;

    @Mock
    private OrderNotificationHandler orderNotificationHandler;

    @Mock
    private DeadLetterPublisher deadLetterPublisher;

    @Test
    void parseOrderEvent_validEnvelope_extractsTypedFields() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String json = """
                {
                  "eventId": "%s",
                  "eventType": "order.created.v1",
                  "occurredAt": "2026-12-29T12:00:00Z",
                  "correlationId": "corr-123",
                  "producer": "order",
                  "payload": {
                    "orderId": "%s",
                    "orderNumber": "ORD-20261229-12345678",
                    "customerId": "%s",
                    "status": "PENDING",
                    "totalAmount": 259.98,
                    "currency": "USD"
                  }
                }
                """.formatted(eventId, orderId, customerId);

        OrderSagaEvent event = parser.parseOrderEvent(json);

        assertThat(event.eventId()).isEqualTo(eventId);
        assertThat(event.eventType()).isEqualTo(OrderSagaConstants.ORDER_CREATED);
        assertThat(event.correlationId()).isEqualTo("corr-123");
        assertThat(event.orderId()).isEqualTo(orderId);
        assertThat(event.customerId()).isEqualTo(customerId);
        assertThat(event.totalAmount()).isEqualByComparingTo("259.98");
    }

    @Test
    void parsePaymentEvent_validEnvelope_extractsTypedFields() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        String json = """
                {
                  "eventId": "%s",
                  "eventType": "payment.failed.v1",
                  "correlationId": "corr-456",
                  "payload": {
                    "orderId": "%s",
                    "amount": 15000.00,
                    "currency": "USD",
                    "reason": "Payment amount exceeds auto-authorization limit"
                  }
                }
                """.formatted(eventId, orderId);

        PaymentSagaEvent event = parser.parsePaymentEvent(json);

        assertThat(event.eventId()).isEqualTo(eventId);
        assertThat(event.eventType()).isEqualTo(OrderSagaConstants.PAYMENT_FAILED);
        assertThat(event.orderId()).isEqualTo(orderId);
        assertThat(event.reason()).contains("auto-authorization limit");
    }

    @Test
    void parseOrderEvent_malformedOrMissingOrderId_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> parser.parseOrderEvent("{not-json"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> parser.parseOrderEvent("""
                {"eventId":"%s","eventType":"order.created.v1","payload":{}}
                """.formatted(UUID.randomUUID())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("orderId");
    }

    @Test
    void simulatedPaymentAdapter_approvesWithinLimitAndDeclinesInvalidOrOverLimit() {
        SimulatedPaymentAuthorizationAdapter adapter =
                new SimulatedPaymentAuthorizationAdapter(new BigDecimal("1000.00"));
        UUID orderId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        PaymentAuthorizationResult approved = adapter.authorize(orderId, customerId, new BigDecimal("500.00"), "USD");
        assertThat(approved.authorized()).isTrue();
        assertThat(approved.paymentReference()).startsWith("PAY-");

        PaymentAuthorizationResult overLimit = adapter.authorize(orderId, customerId, new BigDecimal("1000.01"), "USD");
        assertThat(overLimit.authorized()).isFalse();
        assertThat(overLimit.failureReason()).contains("limit");

        PaymentAuthorizationResult zero = adapter.authorize(orderId, customerId, BigDecimal.ZERO, "USD");
        assertThat(zero.authorized()).isFalse();
    }

    @Test
    void kafkaListener_onMalformedPayload_routesToDlqAndCleansMdc() {
        OrderSagaKafkaListeners listeners = new OrderSagaKafkaListeners(
                parser, paymentSagaHandler, orderSagaCoordinator, orderNotificationHandler, deadLetterPublisher);
        ConsumerRecord<String, String> record = new ConsumerRecord<>("helixcart.order.events", 0, 1L, "order-key", "{bad");
        record.headers().add(CorrelationIdFilter.CORRELATION_ID_HEADER, "corr-dlq".getBytes(StandardCharsets.UTF_8));

        listeners.onOrderEventForPayment(record);

        verifyNoInteractions(paymentSagaHandler);
        verify(deadLetterPublisher).publish(
                eq("helixcart.order.events"),
                eq(OrderSagaConstants.PAYMENT_CONSUMER_GROUP),
                eq("order-key"),
                eq("{bad"),
                eq("corr-dlq"),
                contains("IllegalArgumentException"));
        assertThat(MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID_KEY)).isNull();
    }
}
