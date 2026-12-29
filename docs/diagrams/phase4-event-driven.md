# Phase 4 — Event-Driven Architecture (Transactional Outbox & Kafka)

```mermaid
flowchart LR
    Client["Client / Gateway"] --> OrderAPI["OrderController"]
    OrderAPI --> OrderSvc["OrderCatalogService (@Transactional)"]

    subgraph TX["Single PostgreSQL Transaction"]
        OrderSvc --> OrderTbl[("orders / order_items")]
        OrderSvc --> InvPort["InventoryCatalog"]
        InvPort --> InvTbl[("inventory\n(reserve / release / deductReserved)")]
        OrderSvc --> OutboxWriter["OutboxEventWriter"]
        OutboxWriter --> OutboxTbl[("outbox_events\n(PENDING + ADR-007 envelope)")]
    end

    subgraph Relay["Enabled when HELIXCART_KAFKA_ENABLED=true"]
        Scheduler["OutboxRelayScheduler"] --> RelaySvc["OutboxRelayService\n(backoff + DLQ)"]
        RelaySvc -->|poll ready PENDING| OutboxTbl
        RelaySvc -->|publish keyed by aggregateId| Kafka["Kafka (KRaft)\nhelixcart.order.events"]
        RelaySvc -->|max retries exceeded| DLQ["Kafka DLQ\nhelixcart.dlq.events"]
        RelaySvc -->|mark PUBLISHED / FAILED| OutboxTbl
    end

    Kafka --> Consumer["Downstream Consumer"]
    Consumer --> Idem["IdempotencyGuard\n(INSERT ... ON CONFLICT DO NOTHING)"]
    Idem --> ProcessedTbl[("processed_events\n(event_id, consumer_group)")]
```

## Key Guarantees

- **No dual-writes:** Order state changes, inventory mutations, and `outbox_events` inserts commit or roll back atomically in PostgreSQL.
- **Per-aggregate ordering:** Kafka record keys use `aggregateId` so events for the same order route to the same partition.
- **Correlation propagation:** `X-Correlation-ID` is captured from SLF4J MDC into the `DomainEvent` envelope and forwarded as a Kafka record header.
- **Bounded retries & DLQ:** Failed relays reschedule with capped exponential backoff and move poison messages to `helixcart.dlq.events` after `max-retries`.
- **Consumer-side idempotency:** `processed_events` tracks `(event_id, consumer_group)` atomically so duplicate deliveries are safely skipped.

## Order Saga Choreography (`ADR-008`)

```mermaid
sequenceDiagram
    participant Order as OrderCatalogService
    participant Outbox as outbox_events
    participant KafkaOrder as helixcart.order.events
    participant Payment as PaymentSagaHandler (order-saga-payment)
    participant KafkaPay as helixcart.payment.events
    participant Coord as OrderSagaCoordinator (order-saga-coordinator)
    participant Notify as OrderNotificationHandler (order-saga-notification)
    participant DLQ as helixcart.dlq.events

    Order->>Outbox: Save order (PENDING) + reserve stock + order.created.v1
    Outbox->>KafkaOrder: Relay (key = orderId, X-Correlation-ID)
    KafkaOrder->>Notify: order.created.v1 (idempotent notify)
    KafkaOrder->>Payment: order.created.v1 (idempotent claim)
    alt Payment authorized
        Payment->>Outbox: payment.authorized.v1 (aggregate_type = payment)
        Outbox->>KafkaPay: Relay (key = orderId)
        KafkaPay->>Coord: payment.authorized.v1
        Coord->>Outbox: Transition PENDING -> CONFIRMED + order.confirmed.v1
    else Payment declined
        Payment->>Outbox: payment.failed.v1 (aggregate_type = payment)
        Outbox->>KafkaPay: Relay (key = orderId)
        KafkaPay->>Coord: payment.failed.v1
        Coord->>Outbox: Compensate PENDING -> CANCELLED + release stock + order.cancelled.v1
    else Malformed or unrecoverable record
        Payment-->>DLQ: Route with originalTopic, consumerGroup, errorMessage
        Coord-->>DLQ: Route with originalTopic, consumerGroup, errorMessage
    end
```
