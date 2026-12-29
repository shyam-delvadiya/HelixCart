package com.helixcart.order.saga.application;

import com.helixcart.order.saga.domain.OrderSagaEvent;

/**
 * Port for dispatching customer notifications in response to order lifecycle events.
 */
public interface OrderNotificationPort {

    void notifyOrderEvent(OrderSagaEvent event);
}
