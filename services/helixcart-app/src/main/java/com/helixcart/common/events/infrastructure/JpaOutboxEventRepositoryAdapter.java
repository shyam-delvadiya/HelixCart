package com.helixcart.common.events.infrastructure;

import com.helixcart.common.events.application.OutboxEventRepository;
import com.helixcart.common.events.domain.OutboxEvent;
import com.helixcart.common.events.domain.OutboxStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * JPA adapter implementing {@link OutboxEventRepository}.
 */
@Repository
class JpaOutboxEventRepositoryAdapter implements OutboxEventRepository {

    private final JpaOutboxEventRepository jpaRepository;

    JpaOutboxEventRepositoryAdapter(JpaOutboxEventRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OutboxEvent> findPendingReady(OffsetDateTime now, int limit) {
        return jpaRepository.findReadyByStatus(OutboxStatus.PENDING, now, PageRequest.of(0, limit))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OutboxEvent> findByAggregate(String aggregateType, UUID aggregateId) {
        return jpaRepository.findByAggregateTypeAndAggregateIdOrderByCreatedAtAsc(aggregateType, aggregateId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public void markPublished(UUID eventId, OffsetDateTime publishedAt) {
        jpaRepository.findById(eventId).ifPresent(entity -> {
            entity.markPublished(publishedAt);
            jpaRepository.save(entity);
        });
    }

    @Override
    @Transactional
    public void markRetry(UUID eventId, int retryCount, OffsetDateTime nextAttemptAt, String lastError) {
        jpaRepository.findById(eventId).ifPresent(entity -> {
            entity.markRetry(retryCount, nextAttemptAt, lastError);
            jpaRepository.save(entity);
        });
    }

    @Override
    @Transactional
    public void markFailed(UUID eventId, int retryCount, String lastError) {
        jpaRepository.findById(eventId).ifPresent(entity -> {
            entity.markFailed(retryCount, lastError);
            jpaRepository.save(entity);
        });
    }

    private OutboxEvent toDomain(OutboxEventEntity entity) {
        return new OutboxEvent(
                entity.getId(),
                entity.getAggregateType(),
                entity.getAggregateId(),
                entity.getEventType(),
                entity.getCorrelationId(),
                entity.getPayload(),
                entity.getStatus(),
                entity.getRetryCount(),
                entity.getNextAttemptAt(),
                entity.getCreatedAt(),
                entity.getPublishedAt(),
                entity.getLastError());
    }
}
