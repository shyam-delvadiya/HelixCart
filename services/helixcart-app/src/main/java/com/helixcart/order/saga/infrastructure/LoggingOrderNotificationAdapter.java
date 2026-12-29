package com.helixcart.order.saga.infrastructure;

import com.helixcart.order.saga.application.OrderNotificationPort;
import com.helixcart.order.saga.domain.OrderSagaEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Structured-logging adapter for {@link OrderNotificationPort} until an
 * external email/notification channel is wired in a later phase.
 */
@Component
class LoggingOrderNotificationAdapter implements OrderNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingOrderNotificationAdapter.class);

    @Override
    public void notifyOrderEvent(OrderSagaEvent event) {
        log.info(
                "Order notification queued: eventType={}, orderId={}, orderNumber={}, status={}, eventId={}",
                event.eventType(),
                event.orderId(),
                event.orderNumber(),
                event.status(),
                event.eventId());
    }
}
