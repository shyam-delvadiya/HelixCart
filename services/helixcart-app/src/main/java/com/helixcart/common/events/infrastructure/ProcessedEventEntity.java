package com.helixcart.common.events.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * JPA mapping for the {@code processed_events} consumer idempotency table.
 */
@Entity
@Table(name = "processed_events")
@IdClass(ProcessedEventId.class)
class ProcessedEventEntity {

    @Id
    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Id
    @Column(name = "consumer_group", nullable = false, length = 100)
    private String consumerGroup;

    @Column(name = "event_type", nullable = false, length = 150)
    private String eventType;

    @Column(name = "processed_at", nullable = false)
    private OffsetDateTime processedAt;

    UUID getEventId() {
        return eventId;
    }

    String getConsumerGroup() {
        return consumerGroup;
    }

    String getEventType() {
        return eventType;
    }

    OffsetDateTime getProcessedAt() {
        return processedAt;
    }
}
