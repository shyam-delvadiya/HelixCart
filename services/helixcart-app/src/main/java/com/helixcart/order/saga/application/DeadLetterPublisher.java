package com.helixcart.order.saga.application;

/**
 * Port for forwarding unrecoverable or malformed consumer messages to the DLQ.
 */
public interface DeadLetterPublisher {

    void publish(
            String originalTopic,
            String consumerGroup,
            String key,
            String rawPayload,
            String correlationId,
            String errorMessage);
}
