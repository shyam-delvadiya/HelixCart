package com.helixcart.common.events.infrastructure;

import com.helixcart.common.events.domain.OutboxStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

interface JpaOutboxEventRepository extends JpaRepository<OutboxEventEntity, UUID> {

    @Query("""
            SELECT e FROM OutboxEventEntity e
            WHERE e.status = :status AND e.nextAttemptAt <= :now
            ORDER BY e.nextAttemptAt ASC, e.createdAt ASC
            """)
    List<OutboxEventEntity> findReadyByStatus(
            @Param("status") OutboxStatus status,
            @Param("now") OffsetDateTime now,
            Pageable pageable);

    List<OutboxEventEntity> findByAggregateTypeAndAggregateIdOrderByCreatedAtAsc(
            String aggregateType,
            UUID aggregateId);
}
