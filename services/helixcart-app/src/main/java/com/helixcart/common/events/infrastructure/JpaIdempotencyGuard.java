package com.helixcart.common.events.infrastructure;

import com.helixcart.common.events.application.IdempotencyGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * PostgreSQL-backed {@link IdempotencyGuard} using {@code ON CONFLICT DO NOTHING}
 * so duplicate events are ignored atomically without aborting the active transaction.
 */
@Service
class JpaIdempotencyGuard implements IdempotencyGuard {

    private final JpaProcessedEventRepository repository;

    JpaIdempotencyGuard(JpaProcessedEventRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public boolean tryClaim(UUID eventId, String consumerGroup, String eventType) {
        return repository.insertIfAbsent(eventId, consumerGroup, eventType) == 1;
    }
}
