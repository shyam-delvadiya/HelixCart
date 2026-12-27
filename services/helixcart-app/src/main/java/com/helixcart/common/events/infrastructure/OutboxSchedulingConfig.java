package com.helixcart.common.events.infrastructure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring scheduling only when the Kafka outbox relay is active.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "helixcart.events.kafka.enabled", havingValue = "true")
public class OutboxSchedulingConfig {
}
