package com.helixcart.common.events.infrastructure;

import com.helixcart.common.events.application.OutboxRelayService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically invokes {@link OutboxRelayService#relayPending()} when Kafka
 * publishing is enabled.
 */
@Component
@ConditionalOnProperty(name = "helixcart.events.kafka.enabled", havingValue = "true")
class OutboxRelayScheduler {

    private final OutboxRelayService outboxRelayService;

    OutboxRelayScheduler(OutboxRelayService outboxRelayService) {
        this.outboxRelayService = outboxRelayService;
    }

    @Scheduled(fixedDelayString = "${helixcart.events.kafka.poll-delay-ms:2000}")
    void relay() {
        outboxRelayService.relayPending();
    }
}
