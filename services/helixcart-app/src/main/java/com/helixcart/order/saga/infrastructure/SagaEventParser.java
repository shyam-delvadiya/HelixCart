package com.helixcart.order.saga.infrastructure;

import com.helixcart.order.saga.domain.OrderSagaEvent;
import com.helixcart.order.saga.domain.PaymentSagaEvent;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Parses ADR-007 JSON event envelopes into typed saga records using Jackson 3.
 */
@Component
public class SagaEventParser {

    private final JsonMapper jsonMapper;

    public SagaEventParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public OrderSagaEvent parseOrderEvent(String rawJson) {
        JsonNode root = readTree(rawJson);
        UUID eventId = requireUuid(root, "eventId");
        String eventType = requireString(root, "eventType");
        String correlationId = optionalString(root, "correlationId");

        JsonNode payload = root.get("payload");
        if (payload == null || !payload.isObject()) {
            throw new IllegalArgumentException("Event payload object is required for " + eventType);
        }

        UUID orderId = requireUuid(payload, "orderId");
        String orderNumber = optionalString(payload, "orderNumber");
        UUID customerId = optionalUuid(payload, "customerId");
        String status = optionalString(payload, "status");
        BigDecimal totalAmount = optionalDecimal(payload, "totalAmount");
        String currency = optionalString(payload, "currency");

        return new OrderSagaEvent(
                eventId,
                eventType,
                correlationId,
                orderId,
                orderNumber,
                customerId,
                status,
                totalAmount,
                currency);
    }

    public PaymentSagaEvent parsePaymentEvent(String rawJson) {
        JsonNode root = readTree(rawJson);
        UUID eventId = requireUuid(root, "eventId");
        String eventType = requireString(root, "eventType");
        String correlationId = optionalString(root, "correlationId");

        JsonNode payload = root.get("payload");
        if (payload == null || !payload.isObject()) {
            throw new IllegalArgumentException("Event payload object is required for " + eventType);
        }

        UUID orderId = requireUuid(payload, "orderId");
        UUID customerId = optionalUuid(payload, "customerId");
        BigDecimal amount = optionalDecimal(payload, "amount");
        String currency = optionalString(payload, "currency");
        String paymentReference = optionalString(payload, "paymentReference");
        String reason = optionalString(payload, "reason");

        return new PaymentSagaEvent(
                eventId,
                eventType,
                correlationId,
                orderId,
                customerId,
                amount,
                currency,
                paymentReference,
                reason);
    }

    private JsonNode readTree(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new IllegalArgumentException("Event JSON must not be blank");
        }
        try {
            JsonNode root = jsonMapper.readTree(rawJson);
            if (root == null || !root.isObject()) {
                throw new IllegalArgumentException("Event JSON root must be an object");
            }
            return root;
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Malformed event JSON envelope", ex);
        }
    }

    private String requireString(JsonNode node, String field) {
        String value = optionalString(node, field);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required string field: " + field);
        }
        return value;
    }

    private String optionalString(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) {
            return null;
        }
        if (!child.isString()) {
            throw new IllegalArgumentException("Expected string field: " + field);
        }
        return child.asString();
    }

    private UUID requireUuid(JsonNode node, String field) {
        String raw = requireString(node, field);
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid UUID for field " + field, ex);
        }
    }

    private UUID optionalUuid(JsonNode node, String field) {
        String raw = optionalString(node, field);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid UUID for field " + field, ex);
        }
    }

    private BigDecimal optionalDecimal(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) {
            return null;
        }
        if (child.isNumber()) {
            return child.decimalValue();
        }
        if (child.isString()) {
            try {
                return new BigDecimal(child.asString());
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid decimal value for field " + field, ex);
            }
        }
        throw new IllegalArgumentException("Expected numeric field: " + field);
    }
}
