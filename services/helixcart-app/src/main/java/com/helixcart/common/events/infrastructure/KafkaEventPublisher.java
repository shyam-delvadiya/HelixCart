package com.helixcart.common.events.infrastructure;

import com.helixcart.common.events.application.EventPublisher;
import com.helixcart.common.events.domain.OutboxEvent;
import com.helixcart.config.CorrelationIdFilter;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Kafka implementation of {@link EventPublisher}, active only when
 * {@code helixcart.events.kafka.enabled=true}.
 *
 * <p>Uses {@code aggregateId} as the Kafka record key so all events for a
 * given aggregate (e.g. an order) preserve partition ordering.
 */
@Component
@ConditionalOnProperty(name = "helixcart.events.kafka.enabled", havingValue = "true")
class KafkaEventPublisher implements EventPublisher {

    private static final long SEND_TIMEOUT_SECONDS = 10L;

    private final KafkaTemplate<String, String> kafkaTemplate;

    KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(OutboxEvent event, String topic) {
        ProducerRecord<String, String> record = new ProducerRecord<>(
                topic,
                event.aggregateId().toString(),
                event.payload());
        addHeader(record, "eventId", event.id().toString());
        addHeader(record, "eventType", event.eventType());
        addHeader(record, CorrelationIdFilter.CORRELATION_ID_HEADER, event.correlationId());
        sendBlocking(record, topic);
    }

    @Override
    public void publishToDlq(OutboxEvent event, String dlqTopic, String originalTopic, String errorMessage) {
        ProducerRecord<String, String> record = new ProducerRecord<>(
                dlqTopic,
                event.aggregateId().toString(),
                event.payload());
        addHeader(record, "eventId", event.id().toString());
        addHeader(record, "eventType", event.eventType());
        addHeader(record, CorrelationIdFilter.CORRELATION_ID_HEADER, event.correlationId());
        addHeader(record, "originalTopic", originalTopic);
        addHeader(record, "errorMessage", errorMessage);
        sendBlocking(record, dlqTopic);
    }

    private void sendBlocking(ProducerRecord<String, String> record, String topic) {
        try {
            kafkaTemplate.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing event to topic " + topic, ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new IllegalStateException("Failed to publish event to topic " + topic, ex);
        }
    }

    private void addHeader(ProducerRecord<String, String> record, String key, String value) {
        if (value != null && !value.isBlank()) {
            record.headers().add(key, value.getBytes(StandardCharsets.UTF_8));
        }
    }
}
