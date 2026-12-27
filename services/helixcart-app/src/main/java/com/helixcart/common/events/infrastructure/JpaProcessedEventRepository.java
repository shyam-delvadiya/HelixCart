package com.helixcart.common.events.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

interface JpaProcessedEventRepository extends JpaRepository<ProcessedEventEntity, ProcessedEventId> {

    @Modifying
    @Query(value = """
            INSERT INTO processed_events (event_id, consumer_group, event_type, processed_at)
            VALUES (:eventId, :consumerGroup, :eventType, NOW())
            ON CONFLICT (event_id, consumer_group) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("consumerGroup") String consumerGroup,
            @Param("eventType") String eventType);
}
