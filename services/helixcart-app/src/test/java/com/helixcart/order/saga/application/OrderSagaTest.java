package com.helixcart.order.saga.application;

import com.helixcart.common.events.application.IdempotencyGuard;
import com.helixcart.common.events.application.OutboxEventWriter;
import com.helixcart.order.application.OrderCatalog;
import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderItem;
import com.helixcart.order.domain.OrderStatus;
import com.helixcart.order.saga.domain.OrderSagaConstants;
import com.helixcart.order.saga.domain.OrderSagaEvent;
import com.helixcart.order.saga.domain.PaymentAuthorizationResult;
import com.helixcart.order.saga.domain.PaymentSagaEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderSagaTest {

    @Mock
    private IdempotencyGuard idempotencyGuard;

    @Mock
    private PaymentAuthorizationPort paymentAuthorizationPort;

    @Mock
    private OutboxEventWriter outboxEventWriter;

    @Mock
    private OrderCatalog orderCatalog;

    @Mock
    private OrderNotificationPort orderNotificationPort;

    @Test
    void paymentHandler_whenAuthorized_writesPaymentAuthorizedEvent() {
        PaymentSagaHandler handler = new PaymentSagaHandler(idempotencyGuard, paymentAuthorizationPort, outboxEventWriter);
        OrderSagaEvent event = orderEvent(OrderSagaConstants.ORDER_CREATED, "PENDING", new BigDecimal("199.99"));

        when(idempotencyGuard.tryClaim(event.eventId(), OrderSagaConstants.PAYMENT_CONSUMER_GROUP, OrderSagaConstants.ORDER_CREATED))
                .thenReturn(true);
        when(paymentAuthorizationPort.authorize(event.orderId(), event.customerId(), event.totalAmount(), "USD"))
                .thenReturn(PaymentAuthorizationResult.approve("PAY-12345678"));

        boolean processed = handler.handleOrderEvent(event);

        assertThat(processed).isTrue();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(outboxEventWriter).recordEvent(
                eq(OrderSagaConstants.PAYMENT_AGGREGATE_TYPE),
                eq(event.orderId()),
                eq(OrderSagaConstants.PAYMENT_AUTHORIZED),
                eq(OrderSagaConstants.PAYMENT_PRODUCER),
                payloadCaptor.capture());
        assertThat(payloadCaptor.getValue())
                .containsEntry("orderId", event.orderId())
                .containsEntry("paymentReference", "PAY-12345678");
    }

    @Test
    void paymentHandler_whenDeclined_writesPaymentFailedEventWithReason() {
        PaymentSagaHandler handler = new PaymentSagaHandler(idempotencyGuard, paymentAuthorizationPort, outboxEventWriter);
        OrderSagaEvent event = orderEvent(OrderSagaConstants.ORDER_CREATED, "PENDING", new BigDecimal("25000.00"));

        when(idempotencyGuard.tryClaim(event.eventId(), OrderSagaConstants.PAYMENT_CONSUMER_GROUP, OrderSagaConstants.ORDER_CREATED))
                .thenReturn(true);
        when(paymentAuthorizationPort.authorize(event.orderId(), event.customerId(), event.totalAmount(), "USD"))
                .thenReturn(PaymentAuthorizationResult.decline("Limit exceeded"));

        boolean processed = handler.handleOrderEvent(event);

        assertThat(processed).isTrue();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(outboxEventWriter).recordEvent(
                eq(OrderSagaConstants.PAYMENT_AGGREGATE_TYPE),
                eq(event.orderId()),
                eq(OrderSagaConstants.PAYMENT_FAILED),
                eq(OrderSagaConstants.PAYMENT_PRODUCER),
                payloadCaptor.capture());
        assertThat(payloadCaptor.getValue())
                .containsEntry("orderId", event.orderId())
                .containsEntry("reason", "Limit exceeded");
    }

    @Test
    void paymentHandler_skipsDuplicateAndIrrelevantEvents() {
        PaymentSagaHandler handler = new PaymentSagaHandler(idempotencyGuard, paymentAuthorizationPort, outboxEventWriter);
        OrderSagaEvent confirmed = orderEvent(OrderSagaConstants.ORDER_CONFIRMED, "CONFIRMED", new BigDecimal("50.00"));
        assertThat(handler.handleOrderEvent(confirmed)).isFalse();

        OrderSagaEvent created = orderEvent(OrderSagaConstants.ORDER_CREATED, "PENDING", new BigDecimal("50.00"));
        when(idempotencyGuard.tryClaim(created.eventId(), OrderSagaConstants.PAYMENT_CONSUMER_GROUP, OrderSagaConstants.ORDER_CREATED))
                .thenReturn(false);

        assertThat(handler.handleOrderEvent(created)).isFalse();
        verify(paymentAuthorizationPort, never()).authorize(any(), any(), any(), any());
        verify(outboxEventWriter, never()).recordEvent(any(), any(), any(), any(), any());
    }

    @Test
    void coordinator_whenPaymentAuthorized_confirmsPendingOrder() {
        OrderSagaCoordinator coordinator = new OrderSagaCoordinator(idempotencyGuard, orderCatalog);
        PaymentSagaEvent event = paymentEvent(OrderSagaConstants.PAYMENT_AUTHORIZED, "PAY-1", null);
        Order pending = sampleOrder(event.orderId(), OrderStatus.PENDING);

        when(idempotencyGuard.tryClaim(event.eventId(), OrderSagaConstants.COORDINATOR_CONSUMER_GROUP, OrderSagaConstants.PAYMENT_AUTHORIZED))
                .thenReturn(true);
        when(orderCatalog.get(event.orderId())).thenReturn(pending);

        assertThat(coordinator.handlePaymentEvent(event)).isTrue();
        verify(orderCatalog).transitionStatus(event.orderId(), OrderStatus.CONFIRMED);
    }

    @Test
    void coordinator_whenPaymentFailed_cancelsOrderToReleaseInventory() {
        OrderSagaCoordinator coordinator = new OrderSagaCoordinator(idempotencyGuard, orderCatalog);
        PaymentSagaEvent event = paymentEvent(OrderSagaConstants.PAYMENT_FAILED, null, "Declined");
        Order pending = sampleOrder(event.orderId(), OrderStatus.PENDING);

        when(idempotencyGuard.tryClaim(event.eventId(), OrderSagaConstants.COORDINATOR_CONSUMER_GROUP, OrderSagaConstants.PAYMENT_FAILED))
                .thenReturn(true);
        when(orderCatalog.get(event.orderId())).thenReturn(pending);

        assertThat(coordinator.handlePaymentEvent(event)).isTrue();
        verify(orderCatalog).transitionStatus(event.orderId(), OrderStatus.CANCELLED);
    }

    @Test
    void coordinator_skipsAlreadyTransitionedOrderAndDuplicates() {
        OrderSagaCoordinator coordinator = new OrderSagaCoordinator(idempotencyGuard, orderCatalog);
        PaymentSagaEvent event = paymentEvent(OrderSagaConstants.PAYMENT_AUTHORIZED, "PAY-1", null);

        when(idempotencyGuard.tryClaim(event.eventId(), OrderSagaConstants.COORDINATOR_CONSUMER_GROUP, OrderSagaConstants.PAYMENT_AUTHORIZED))
                .thenReturn(true);
        when(orderCatalog.get(event.orderId())).thenReturn(sampleOrder(event.orderId(), OrderStatus.CONFIRMED));

        assertThat(coordinator.handlePaymentEvent(event)).isFalse();
        verify(orderCatalog, never()).transitionStatus(any(), any());
    }

    @Test
    void notificationHandler_dispatchesSupportedEventOnceAndSkipsDuplicate() {
        OrderNotificationHandler handler = new OrderNotificationHandler(idempotencyGuard, orderNotificationPort);
        OrderSagaEvent event = orderEvent(OrderSagaConstants.ORDER_CONFIRMED, "CONFIRMED", new BigDecimal("99.00"));

        when(idempotencyGuard.tryClaim(event.eventId(), OrderSagaConstants.NOTIFICATION_CONSUMER_GROUP, OrderSagaConstants.ORDER_CONFIRMED))
                .thenReturn(true)
                .thenReturn(false);

        assertThat(handler.handleOrderEvent(event)).isTrue();
        assertThat(handler.handleOrderEvent(event)).isFalse();
        verify(orderNotificationPort).notifyOrderEvent(event);
    }

    private OrderSagaEvent orderEvent(String eventType, String status, BigDecimal amount) {
        return new OrderSagaEvent(
                UUID.randomUUID(),
                eventType,
                UUID.randomUUID().toString(),
                UUID.randomUUID(),
                "ORD-20261229-ABCDEFGH",
                UUID.randomUUID(),
                status,
                amount,
                "USD");
    }

    private PaymentSagaEvent paymentEvent(String eventType, String reference, String reason) {
        return new PaymentSagaEvent(
                UUID.randomUUID(),
                eventType,
                UUID.randomUUID().toString(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("199.99"),
                "USD",
                reference,
                reason);
    }

    private Order sampleOrder(UUID orderId, OrderStatus status) {
        OffsetDateTime now = OffsetDateTime.now();
        OrderItem item = new OrderItem(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "SKU-001",
                "Keyboard",
                2,
                new BigDecimal("100.00"),
                new BigDecimal("200.00"),
                now);
        return new Order(
                orderId,
                "ORD-20261229-ABCDEFGH",
                UUID.randomUUID(),
                status,
                new BigDecimal("200.00"),
                "USD",
                null,
                List.of(item),
                now,
                now);
    }
}
