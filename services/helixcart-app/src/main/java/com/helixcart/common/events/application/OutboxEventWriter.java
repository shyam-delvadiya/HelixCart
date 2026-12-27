package com.helixcart.common.events.application;

import java.util.UUID;

/**
 * Application port for recording domain events in the transactional outbox
 * within the caller's active database transaction.
 */
public interface OutboxEventWriter {

    UUID recordEvent(
            String aggregateType,
            UUID aggregateId,
            String eventType,
            String producer,
            Object payload);
}
