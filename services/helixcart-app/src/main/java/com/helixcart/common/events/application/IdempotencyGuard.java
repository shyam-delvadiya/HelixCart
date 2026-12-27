package com.helixcart.common.events.application;

import java.util.UUID;

/**
 * Consumer-side deduplication port backed by {@code processed_events}.
 *
 * <p>Implementations must atomically record {@code (eventId, consumerGroup)}
 * so duplicate Kafka deliveries are ignored safely across concurrent workers.
 */
public interface IdempotencyGuard {

    /**
     * Attempts to claim an event for processing by the given consumer group.
     *
     * @return {@code true} if this caller claimed the event and should process it;
     *         {@code false} if the event was already processed by this consumer group.
     */
    boolean tryClaim(UUID eventId, String consumerGroup, String eventType);
}
