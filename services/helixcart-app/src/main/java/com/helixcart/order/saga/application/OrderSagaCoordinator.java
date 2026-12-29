package com.helixcart.order.saga.application;

import com.helixcart.common.events.application.IdempotencyGuard;
import com.helixcart.order.application.OrderCatalog;
import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderStatus;
import com.helixcart.order.saga.domain.OrderSagaConstants;
import com.helixcart.order.saga.domain.PaymentSagaEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coordinates order confirmation and compensating cancellation when payment
 * saga outcome events arrive on {@code helixcart.payment.events}.
 */
@Service
public class OrderSagaCoordinator {

    private static final Logger log = LoggerFactory.getLogger(OrderSagaCoordinator.class);

    private final IdempotencyGuard idempotencyGuard;
    private final OrderCatalog orderCatalog;

    public OrderSagaCoordinator(IdempotencyGuard idempotencyGuard, OrderCatalog orderCatalog) {
        this.idempotencyGuard = idempotencyGuard;
        this.orderCatalog = orderCatalog;
    }

    /**
     * Applies payment authorization or compensation for the referenced order.
     *
     * @return {@code true} if an order transition occurred, {@code false} if ignored as duplicate or non-applicable
     */
    @Transactional
    public boolean handlePaymentEvent(PaymentSagaEvent event) {
        if (event == null) {
            return false;
        }

        OrderStatus targetStatus;
        if (OrderSagaConstants.PAYMENT_AUTHORIZED.equals(event.eventType())) {
            targetStatus = OrderStatus.CONFIRMED;
        } else if (OrderSagaConstants.PAYMENT_FAILED.equals(event.eventType())) {
            targetStatus = OrderStatus.CANCELLED;
        } else {
            return false;
        }

        if (!idempotencyGuard.tryClaim(
                event.eventId(),
                OrderSagaConstants.COORDINATOR_CONSUMER_GROUP,
                event.eventType())) {
            log.debug("Skipping duplicate payment event {} for consumer group {}",
                    event.eventId(), OrderSagaConstants.COORDINATOR_CONSUMER_GROUP);
            return false;
        }

        Order order = orderCatalog.get(event.orderId());
        if (!order.status().canTransitionTo(targetStatus)) {
            log.info("Skipping saga transition {} -> {} for order {} (eventId={})",
                    order.status(), targetStatus, event.orderId(), event.eventId());
            return false;
        }

        // OrderCatalog.transitionStatus releases reserved inventory atomically on CANCELLED
        // and records order.confirmed.v1 / order.cancelled.v1 in outbox_events.
        orderCatalog.transitionStatus(event.orderId(), targetStatus);
        log.info("Saga transitioned order {} from {} to {} (eventType={}, eventId={})",
                event.orderId(), order.status(), targetStatus, event.eventType(), event.eventId());
        return true;
    }
}
