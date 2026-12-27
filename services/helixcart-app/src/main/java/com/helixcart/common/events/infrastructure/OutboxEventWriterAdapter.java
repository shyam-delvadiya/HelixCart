package com.helixcart.common.events.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.helixcart.common.events.application.OutboxEventWriter;
import com.helixcart.common.events.domain.DomainEvent;
import com.helixcart.config.CorrelationIdFilter;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Persists ADR-007 domain event envelopes into {@code outbox_events} within
 * the caller's database transaction so state changes and events commit atomically.
 */
@Component
class OutboxEventWriterAdapter implements OutboxEventWriter {

    private final JpaOutboxEventRepository jpaRepository;
    private final ObjectMapper objectMapper;

    OutboxEventWriterAdapter(JpaOutboxEventRepository jpaRepository, ObjectMapper objectMapper) {
        this.jpaRepository = jpaRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID recordEvent(
            String aggregateType,
            UUID aggregateId,
            String eventType,
            String producer,
            Object payload) {
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.now();
        String correlationId = MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID_KEY);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }

        DomainEvent envelope = new DomainEvent(
                eventId,
                eventType,
                occurredAt,
                correlationId,
                producer,
                payload);

        String serializedEnvelope = serialize(envelope, eventType);
        OffsetDateTime createdAt = OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC);

        OutboxEventEntity entity = OutboxEventEntity.pending(
                eventId,
                aggregateType,
                aggregateId,
                eventType,
                correlationId,
                serializedEnvelope,
                createdAt);
        jpaRepository.save(entity);
        return eventId;
    }

    private String serialize(DomainEvent envelope, String eventType) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize domain event envelope for type " + eventType, ex);
        }
    }
}
