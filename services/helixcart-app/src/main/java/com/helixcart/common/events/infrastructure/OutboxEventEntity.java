package com.helixcart.common.events.infrastructure;

import com.helixcart.common.events.domain.OutboxStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * JPA mapping for the {@code outbox_events} table.
 */
@Entity
@Table(name = "outbox_events")
class OutboxEventEntity {

    @Id
    private UUID id;

    @Column(name = "aggregate_type", nullable = false, length = 100)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, length = 150)
    private String eventType;

    @Column(name = "correlation_id", length = 100)
    private String correlationId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OutboxStatus status;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "next_attempt_at", nullable = false)
    private OffsetDateTime nextAttemptAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @Column(name = "last_error")
    private String lastError;

    static OutboxEventEntity pending(
            UUID id,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            String correlationId,
            String payload,
            OffsetDateTime createdAt) {
        OutboxEventEntity entity = new OutboxEventEntity();
        entity.id = id;
        entity.aggregateType = aggregateType;
        entity.aggregateId = aggregateId;
        entity.eventType = eventType;
        entity.correlationId = correlationId;
        entity.payload = payload;
        entity.status = OutboxStatus.PENDING;
        entity.retryCount = 0;
        entity.createdAt = createdAt;
        entity.nextAttemptAt = createdAt;
        return entity;
    }

    @PrePersist
    void prePersist() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (nextAttemptAt == null) {
            nextAttemptAt = now;
        }
        if (status == null) {
            status = OutboxStatus.PENDING;
        }
    }

    void markPublished(OffsetDateTime publishedAt) {
        this.status = OutboxStatus.PUBLISHED;
        this.publishedAt = publishedAt;
        this.lastError = null;
    }

    void markRetry(int retryCount, OffsetDateTime nextAttemptAt, String lastError) {
        this.status = OutboxStatus.PENDING;
        this.retryCount = retryCount;
        this.nextAttemptAt = nextAttemptAt;
        this.lastError = lastError;
    }

    void markFailed(int retryCount, String lastError) {
        this.status = OutboxStatus.FAILED;
        this.retryCount = retryCount;
        this.lastError = lastError;
    }

    UUID getId() {
        return id;
    }

    String getAggregateType() {
        return aggregateType;
    }

    UUID getAggregateId() {
        return aggregateId;
    }

    String getEventType() {
        return eventType;
    }

    String getCorrelationId() {
        return correlationId;
    }

    String getPayload() {
        return payload;
    }

    OutboxStatus getStatus() {
        return status;
    }

    int getRetryCount() {
        return retryCount;
    }

    OffsetDateTime getNextAttemptAt() {
        return nextAttemptAt;
    }

    OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    OffsetDateTime getPublishedAt() {
        return publishedAt;
    }

    String getLastError() {
        return lastError;
    }
}
