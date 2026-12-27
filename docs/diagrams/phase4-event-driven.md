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
