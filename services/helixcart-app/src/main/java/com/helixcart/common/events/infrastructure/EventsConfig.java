package com.helixcart.common.events.infrastructure;

import com.helixcart.common.events.application.EventPublisher;
import com.helixcart.common.events.application.OutboxEventRepository;
import com.helixcart.common.events.application.OutboxRelayService;
import com.helixcart.common.events.application.OutboxRelaySettings;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires eventing configuration properties and conditionally registers the
 * {@link OutboxRelayService} bean when Kafka publishing is enabled.
 */
@Configuration
@EnableConfigurationProperties(EventProperties.class)
public class EventsConfig {

    @Bean
    @ConditionalOnProperty(name = "helixcart.events.kafka.enabled", havingValue = "true")
    OutboxRelayService outboxRelayService(
            OutboxEventRepository outboxEventRepository,
            EventPublisher eventPublisher,
            EventProperties properties) {
        OutboxRelaySettings settings = new OutboxRelaySettings(
                properties.getTopicPrefix(),
                properties.getDlqTopic(),
                properties.getMaxRetries(),
                properties.getBaseBackoffSeconds(),
                properties.getMaxBackoffSeconds(),
                properties.getBatchSize());
        return new OutboxRelayService(outboxEventRepository, eventPublisher, settings);
    }
}
