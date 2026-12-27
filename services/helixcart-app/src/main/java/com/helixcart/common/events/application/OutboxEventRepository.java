package com.helixcart.common.events.application;

import com.helixcart.common.events.domain.OutboxEvent;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Repository port for querying and updating transactional outbox entries.
 */
public interface OutboxEventRepository {

    List<OutboxEvent> findPendingReady(OffsetDateTime now, int limit);

    List<OutboxEvent> findByAggregate(String aggregateType, UUID aggregateId);

    void markPublished(UUID eventId, OffsetDateTime publishedAt);

    void markRetry(UUID eventId, int retryCount, OffsetDateTime nextAttemptAt, String lastError);

    void markFailed(UUID eventId, int retryCount, String lastError);
}
