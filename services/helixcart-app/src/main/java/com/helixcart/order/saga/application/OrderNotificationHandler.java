package com.helixcart.order.saga.application;

import com.helixcart.common.events.application.IdempotencyGuard;
import com.helixcart.order.saga.domain.OrderSagaConstants;
import com.helixcart.order.saga.domain.OrderSagaEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Notification consumer step of the Order Saga.
 *
 * <p>Consumes order lifecycle events idempotently using its own consumer group so
 * notifications evolve independently from payment and fulfillment coordination.
 */
@Service
public class OrderNotificationHandler {

    private static final Logger log = LoggerFactory.getLogger(OrderNotificationHandler.class);
    private static final Set<String> SUPPORTED_EVENT_TYPES = Set.of(
            OrderSagaConstants.ORDER_CREATED,
            OrderSagaConstants.ORDER_CONFIRMED,
            OrderSagaConstants.ORDER_SHIPPED,
            OrderSagaConstants.ORDER_CANCELLED);

    private final IdempotencyGuard idempotencyGuard;
    private final OrderNotificationPort orderNotificationPort;

    public OrderNotificationHandler(
            IdempotencyGuard idempotencyGuard,
            OrderNotificationPort orderNotificationPort) {
        this.idempotencyGuard = idempotencyGuard;
        this.orderNotificationPort = orderNotificationPort;
    }

    /**
     * Dispatches a notification for supported order lifecycle events.
     *
     * @return {@code true} if notification was dispatched, {@code false} if skipped
     */
    @Transactional
    public boolean handleOrderEvent(OrderSagaEvent event) {
        if (event == null || !SUPPORTED_EVENT_TYPES.contains(event.eventType())) {
            return false;
        }

        if (!idempotencyGuard.tryClaim(
                event.eventId(),
                OrderSagaConstants.NOTIFICATION_CONSUMER_GROUP,
                event.eventType())) {
            log.debug("Skipping duplicate notification event {} for consumer group {}",
                    event.eventId(), OrderSagaConstants.NOTIFICATION_CONSUMER_GROUP);
            return false;
        }

        orderNotificationPort.notifyOrderEvent(event);
        return true;
    }
}
