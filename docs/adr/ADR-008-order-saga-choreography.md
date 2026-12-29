# ADR-008: Choreography-Based Order Saga

**Date:** 2026-12-29
**Status:** Accepted

---

## Context

Phase 4 Slice 1 delivered the local Kafka (KRaft) compose profile, Flyway V3 schema (`outbox_events` and `processed_events`), transactional outbox writer, exponential-backoff relay with DLQ publishing, `IdempotencyGuard`, and shipment reserved-stock deduction.

To finish Phase 4, HelixCart needs an event-driven Saga pattern that coordinates order confirmation and compensating inventory release across decoupled consumers without distributed 2PC locks or dual-writes.

---

## Decision

Adopt a **choreography-based Order Saga** inside `com.helixcart.order.saga` using three independent Kafka consumer groups over the existing ADR-007 event envelope and transactional outbox:

1. **Payment step (`order-saga-payment` on `helixcart.order.events`):**
   - Processes `order.created.v1` idempotently via `IdempotencyGuard`.
   - Delegates authorization to `PaymentAuthorizationPort` (backed by a configurable Phase 4 simulation adapter until a standalone Payment service is extracted in Phase 5).
   - Writes `payment.authorized.v1` or `payment.failed.v1` atomically to `outbox_events` (`aggregate_type="payment"`), which `OutboxRelayService` routes to `helixcart.payment.events` keyed by `orderId`.
2. **Order Saga coordinator (`order-saga-coordinator` on `helixcart.payment.events`):**
   - Processes payment outcome events idempotently via `IdempotencyGuard`.
   - On `payment.authorized.v1`, transitions the order to `CONFIRMED` via `OrderCatalog.transitionStatus(...)`.
   - On `payment.failed.v1`, runs the **compensating action**: transitions the order to `CANCELLED` via `OrderCatalog.transitionStatus(...)`, which releases reserved inventory atomically and writes `order.cancelled.v1`.
   - Safely skips duplicate or out-of-order terminal transitions rather than causing infinite retries.
3. **Notification step (`order-saga-notification` on `helixcart.order.events`):**
   - Processes order lifecycle events (`order.created.v1`, `order.confirmed.v1`, `order.shipped.v1`, `order.cancelled.v1`) idempotently via `IdempotencyGuard`.
   - Dispatches via `OrderNotificationPort` with `X-Correlation-ID` propagated via SLF4J MDC.
4. **Poison-message handling & gating:**
   - Malformed payloads or unrecoverable errors are forwarded to `helixcart.dlq.events` with `originalTopic`, `consumerGroup`, `errorMessage`, and `X-Correlation-ID` headers.
   - All Kafka listeners are gated behind `helixcart.events.kafka.enabled=true` so local and CI runs without Kafka keep booting cleanly.
   - Because `IdempotencyGuard.tryClaim(...)` participates in the handler's `@Transactional` boundary, a transient runtime failure rolls back both the domain change and the `processed_events` claim together.

---

## Consequences

### Positive
- Reuses existing `outbox_events`, `processed_events`, and `OutboxRelayService` with **no additional database migration**.
- Preserves modular-monolith and future service-extraction boundaries (`PaymentAuthorizationPort` and `OrderNotificationPort` swap cleanly for HTTP/Kafka adapters in Phase 5).
- Satisfies all ArchUnit rules (`domain` stays framework-free, `application` never touches `infrastructure`/`api`).

### Negative
- Order confirmation is eventually consistent when Kafka is enabled (orders remain `PENDING` briefly until payment authorization commits).
- Requires operator monitoring of `helixcart.dlq.events` (alerting arrives in Phase 6).

---

## References

- `docs/adr/ADR-007-inter-service-communication-patterns.md`
- `docs/diagrams/phase4-event-driven.md`
- `.rules/module-boundary-rules.md`
