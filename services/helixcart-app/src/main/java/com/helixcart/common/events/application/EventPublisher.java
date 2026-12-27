package com.helixcart.common.events.application;

import com.helixcart.common.events.domain.OutboxEvent;

/**
 * Transport port for publishing outbox events to a message broker and its DLQ.
 */
public interface EventPublisher {

    void publish(OutboxEvent event, String topic);

    void publishToDlq(OutboxEvent event, String dlqTopic, String originalTopic, String errorMessage);
}
