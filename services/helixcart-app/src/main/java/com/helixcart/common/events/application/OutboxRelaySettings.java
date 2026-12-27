package com.helixcart.common.events.application;

/**
 * Immutable relay configuration passed into {@link OutboxRelayService}.
 */
public record OutboxRelaySettings(
        String topicPrefix,
        String dlqTopic,
        int maxRetries,
        long baseBackoffSeconds,
        long maxBackoffSeconds,
        int batchSize) {

    public OutboxRelaySettings {
        if (topicPrefix == null || topicPrefix.isBlank()) {
            throw new IllegalArgumentException("topicPrefix must not be blank");
        }
        if (dlqTopic == null || dlqTopic.isBlank()) {
            throw new IllegalArgumentException("dlqTopic must not be blank");
        }
        if (maxRetries <= 0) {
            throw new IllegalArgumentException("maxRetries must be positive");
        }
        if (baseBackoffSeconds <= 0) {
            throw new IllegalArgumentException("baseBackoffSeconds must be positive");
        }
        if (maxBackoffSeconds < baseBackoffSeconds) {
            throw new IllegalArgumentException("maxBackoffSeconds must be >= baseBackoffSeconds");
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be positive");
        }
    }
}
