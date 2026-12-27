package com.helixcart.common.events.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Standard asynchronous domain event envelope defined in ADR-007.
 *
 * <p>Persisted verbatim as JSON in the transactional outbox so retries publish
 * the exact same {@code eventId}, timestamp, and correlation metadata.
 */
public record DomainEvent(
        UUID eventId,
        String eventType,
        Instant occurredAt,
        String correlationId,
        String producer,
        Object payload) {
}
