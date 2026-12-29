package com.helixcart.order.saga.infrastructure;

import com.helixcart.common.events.infrastructure.EventProperties;
import com.helixcart.config.CorrelationIdFilter;
import com.helixcart.order.saga.application.DeadLetterPublisher;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Kafka implementation of {@link DeadLetterPublisher}, routing malformed or
 * unrecoverable consumer messages to the configured DLQ topic.
 */
@Component
@ConditionalOnProperty(name = "helixcart.events.kafka.enabled", havingValue = "true")
class KafkaDeadLetterPublisher implements DeadLetterPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaDeadLetterPublisher.class);
    private static final long SEND_TIMEOUT_SECONDS = 10L;

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final EventProperties eventProperties;

    KafkaDeadLetterPublisher(KafkaTemplate<String, String> kafkaTemplate, EventProperties eventProperties) {
        this.kafkaTemplate = kafkaTemplate;
        this.eventProperties = eventProperties;
    }

    @Override
    public void publish(
            String originalTopic,
            String consumerGroup,
            String key,
            String rawPayload,
            String correlationId,
            String errorMessage) {
        String dlqTopic = eventProperties.getDlqTopic();
        ProducerRecord<String, String> record = new ProducerRecord<>(
                dlqTopic,
                key == null ? "unknown" : key,
                rawPayload == null ? "" : rawPayload);
        addHeader(record, "originalTopic", originalTopic);
        addHeader(record, "consumerGroup", consumerGroup);
        addHeader(record, "errorMessage", errorMessage);
        addHeader(record, CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId);

        try {
            kafkaTemplate.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.warn("Routed failed message to DLQ {} (originalTopic={}, consumerGroup={}, reason={})",
                    dlqTopic, originalTopic, consumerGroup, errorMessage);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing poison message to DLQ " + dlqTopic, ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new IllegalStateException("Failed to publish poison message to DLQ " + dlqTopic, ex);
        }
    }

    private void addHeader(ProducerRecord<String, String> record, String key, String value) {
        if (value != null && !value.isBlank()) {
            record.headers().add(key, value.getBytes(StandardCharsets.UTF_8));
        }
    }
}
