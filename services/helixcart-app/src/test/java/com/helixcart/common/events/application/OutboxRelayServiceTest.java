package com.helixcart.common.events.application;

import com.helixcart.common.events.domain.OutboxEvent;
import com.helixcart.common.events.domain.OutboxStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxRelayServiceTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-27T18:00:00Z");
    private static final OffsetDateTime FIXED_NOW = OffsetDateTime.ofInstant(FIXED_INSTANT, ZoneOffset.UTC);
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private EventPublisher eventPublisher;

    @Test
    void relayPending_onSuccess_publishesToAggregateTopicAndMarksPublished() {
        OutboxRelaySettings settings = new OutboxRelaySettings("helixcart", "helixcart.dlq.events", 5, 2, 300, 50);
        OutboxRelayService service = new OutboxRelayService(outboxEventRepository, eventPublisher, settings, FIXED_CLOCK);
        OutboxEvent event = pendingEvent(0);

        when(outboxEventRepository.findPendingReady(FIXED_NOW, 50)).thenReturn(List.of(event));

        int published = service.relayPending();

        assertThat(published).isEqualTo(1);
        verify(eventPublisher).publish(event, "helixcart.order.events");
        verify(outboxEventRepository).markPublished(event.id(), FIXED_NOW);
        verify(outboxEventRepository, never()).markRetry(any(), eq(1), any(), any());
        verify(outboxEventRepository, never()).markFailed(any(), eq(1), any());
    }

    @Test
    void relayPending_onTransientFailure_schedulesExponentialBackoffRetry() {
        OutboxRelaySettings settings = new OutboxRelaySettings("helixcart", "helixcart.dlq.events", 5, 2, 300, 50);
        OutboxRelayService service = new OutboxRelayService(outboxEventRepository, eventPublisher, settings, FIXED_CLOCK);
        OutboxEvent event = pendingEvent(2); // Next attempt is #3 -> 2 * 2^(3-1) = 8s

        when(outboxEventRepository.findPendingReady(FIXED_NOW, 50)).thenReturn(List.of(event));
        doThrow(new RuntimeException("Broker unavailable"))
                .when(eventPublisher).publish(event, "helixcart.order.events");

        int published = service.relayPending();

        assertThat(published).isEqualTo(0);
        verify(outboxEventRepository).markRetry(
                eq(event.id()),
                eq(3),
                eq(FIXED_NOW.plusSeconds(8)),
                eq("RuntimeException: Broker unavailable"));
        verify(eventPublisher, never()).publishToDlq(any(), any(), any(), any());
        verify(outboxEventRepository, never()).markFailed(any(), eq(3), any());
    }

    @Test
    void relayPending_whenMaxRetriesReached_publishesToDlqAndMarksFailed() {
        OutboxRelaySettings settings = new OutboxRelaySettings("helixcart", "helixcart.dlq.events", 3, 2, 300, 50);
        OutboxRelayService service = new OutboxRelayService(outboxEventRepository, eventPublisher, settings, FIXED_CLOCK);
        OutboxEvent event = pendingEvent(2); // Next attempt is #3 == maxRetries

        when(outboxEventRepository.findPendingReady(FIXED_NOW, 50)).thenReturn(List.of(event));
        doThrow(new RuntimeException("Poison payload"))
                .when(eventPublisher).publish(event, "helixcart.order.events");

        int published = service.relayPending();

        assertThat(published).isEqualTo(0);
        verify(eventPublisher).publishToDlq(
                eq(event),
                eq("helixcart.dlq.events"),
                eq("helixcart.order.events"),
                eq("RuntimeException: Poison payload"));
        verify(outboxEventRepository).markFailed(
                eq(event.id()),
                eq(3),
                eq("RuntimeException: Poison payload"));
    }

    @Test
    void relayPending_capsBackoffAtMaxBackoffSeconds() {
        OutboxRelaySettings settings = new OutboxRelaySettings("helixcart", "helixcart.dlq.events", 20, 5, 30, 50);
        OutboxRelayService service = new OutboxRelayService(outboxEventRepository, eventPublisher, settings, FIXED_CLOCK);

        assertThat(service.computeBackoffSeconds(1)).isEqualTo(5);
        assertThat(service.computeBackoffSeconds(2)).isEqualTo(10);
        assertThat(service.computeBackoffSeconds(3)).isEqualTo(20);
        assertThat(service.computeBackoffSeconds(4)).isEqualTo(30);
        assertThat(service.computeBackoffSeconds(15)).isEqualTo(30);
    }

    private OutboxEvent pendingEvent(int retryCount) {
        return new OutboxEvent(
                UUID.randomUUID(),
                "order",
                UUID.randomUUID(),
                "order.created.v1",
                UUID.randomUUID().toString(),
                "{\"eventType\":\"order.created.v1\"}",
                OutboxStatus.PENDING,
                retryCount,
                FIXED_NOW,
                FIXED_NOW,
                null,
                null);
    }
}
