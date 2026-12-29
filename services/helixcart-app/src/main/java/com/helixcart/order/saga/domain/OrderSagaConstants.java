package com.helixcart.order.saga.domain;

/**
 * Canonical Kafka event type and consumer-group constants shared by the Order Saga.
 */
public final class OrderSagaConstants {

    public static final String ORDER_CREATED = "order.created.v1";
    public static final String ORDER_CONFIRMED = "order.confirmed.v1";
    public static final String ORDER_SHIPPED = "order.shipped.v1";
    public static final String ORDER_CANCELLED = "order.cancelled.v1";

    public static final String PAYMENT_AUTHORIZED = "payment.authorized.v1";
    public static final String PAYMENT_FAILED = "payment.failed.v1";

    public static final String PAYMENT_AGGREGATE_TYPE = "payment";
    public static final String PAYMENT_PRODUCER = "payment";

    public static final String PAYMENT_CONSUMER_GROUP = "order-saga-payment";
    public static final String COORDINATOR_CONSUMER_GROUP = "order-saga-coordinator";
    public static final String NOTIFICATION_CONSUMER_GROUP = "order-saga-notification";

    private OrderSagaConstants() {
    }
}
