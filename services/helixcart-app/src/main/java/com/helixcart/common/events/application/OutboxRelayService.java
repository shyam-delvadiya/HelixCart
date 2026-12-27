package com.helixcart.common.events.application;

import com.helixcart.common.events.domain.OutboxEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Polls pending outbox events and relays them to the configured broker with
 * exponential backoff retries and Dead Letter Queue (DLQ) fallback.
 */
public class OutboxRelayService {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayService.class);
    private static final int MAX_ERROR_LENGTH = 2000;

    private final OutboxEventRepository outboxEventRepository;
    private final EventPublisher eventPublisher;
    private final OutboxRelaySettings settings;
    private final Clock clock;

    public OutboxRelayService(
            OutboxEventRepository outboxEventRepository,
            EventPublisher eventPublisher,
            OutboxRelaySettings settings) {
        this(outboxEventRepository, eventPublisher, settings, Clock.systemUTC());
    }

    public OutboxRelayService(
            OutboxEventRepository outboxEventRepository,
            EventPublisher eventPublisher,
            OutboxRelaySettings settings,
            Clock clock) {
        this.outboxEventRepository = outboxEventRepository;
        this.eventPublisher = eventPublisher;
        this.settings = settings;
        this.clock = clock;
    }

    /**
     * Relays up to {@code settings.batchSize()} ready pending outbox events.
     *
     * @return number of events successfully published
     */
    public int relayPending() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<OutboxEvent> pending = outboxEventRepository.findPendingReady(now, settings.batchSize());
        int publishedCount = 0;

        for (OutboxEvent event : pending) {
            String topic = topicFor(event);
            try {
                eventPublisher.publish(event, topic);
                outboxEventRepository.markPublished(event.id(), OffsetDateTime.now(clock));
                publishedCount++;
            } catch (RuntimeException ex) {
                handlePublishFailure(event, topic, ex);
            }
        }

        return publishedCount;
    }

    public String topicFor(OutboxEvent event) {
        return settings.topicPrefix() + "." + event.aggregateType().toLowerCase(Locale.ROOT) + ".events";
    }

    long computeBackoffSeconds(int nextRetryCount) {
        int exponent = Math.max(0, Math.min(nextRetryCount - 1, 20));
        long multiplier = 1L << exponent;
        long delay;
        try {
            delay = Math.multiplyExact(settings.baseBackoffSeconds(), multiplier);
        } catch (ArithmeticException overflow) {
            delay = settings.maxBackoffSeconds();
        }
        return Math.min(delay, settings.maxBackoffSeconds());
    }

    private void handlePublishFailure(OutboxEvent event, String topic, RuntimeException ex) {
        int nextRetryCount = event.retryCount() + 1;
        String errorMessage = truncateError(ex);

        if (nextRetryCount >= settings.maxRetries()) {
            try {
                eventPublisher.publishToDlq(event, settings.dlqTopic(), topic, errorMessage);
            } catch (RuntimeException dlqEx) {
                log.error(
                        "Failed to publish outbox event {} to DLQ topic {}",
                        event.id(),
                        settings.dlqTopic(),
                        dlqEx);
                errorMessage = truncateError("Publish failed: " + errorMessage + " | DLQ failed: " + dlqEx.getMessage());
            }
            outboxEventRepository.markFailed(event.id(), nextRetryCount, errorMessage);
            log.warn(
                    "Outbox event {} marked FAILED after {} attempts (type={}, topic={})",
                    event.id(),
                    nextRetryCount,
                    event.eventType(),
                    topic);
            return;
        }

        long backoffSeconds = computeBackoffSeconds(nextRetryCount);
        OffsetDateTime nextAttemptAt = OffsetDateTime.now(clock).plusSeconds(backoffSeconds);
        outboxEventRepository.markRetry(event.id(), nextRetryCount, nextAttemptAt, errorMessage);
        log.warn(
                "Outbox event {} publish failed (attempt {}/{}), retrying in {}s (type={}, topic={})",
                event.id(),
                nextRetryCount,
                settings.maxRetries(),
                backoffSeconds,
                event.eventType(),
                topic);
    }

    private String truncateError(Throwable ex) {
        String message = ex.getMessage();
        String combined = (message == null || message.isBlank())
                ? ex.getClass().getSimpleName()
                : ex.getClass().getSimpleName() + ": " + message;
        return truncateError(combined);
    }

    private String truncateError(String message) {
        if (message == null) {
            return "";
        }
        return message.length() <= MAX_ERROR_LENGTH
                ? message
                : message.substring(0, MAX_ERROR_LENGTH);
    }
}
