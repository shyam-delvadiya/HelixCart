package com.helixcart.common.events.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Framework-free representation of a transactional outbox event row.
 */
public record OutboxEvent(
        UUID id,
        String aggregateType,
        UUID aggregateId,
        String eventType,
        String correlationId,
        String payload,
        OutboxStatus status,
        int retryCount,
        OffsetDateTime nextAttemptAt,
        OffsetDateTime createdAt,
        OffsetDateTime publishedAt,
        String lastError) {
}
