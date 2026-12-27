# ADR-007: Inter-Service Communication Patterns

**Date:** 2026-12-27
**Status:** Accepted

---

## Context

With `gateway/helixcart-gateway` established in Phase 3 (`ADR-005`) and clean module boundaries enforced inside `helixcart-app` via ArchUnit, HelixCart needs explicit rules for how modules and future extracted services communicate—both synchronously and asynchronously—before introducing Kafka in Phase 4 and extracting services in Phase 5.

---

## Decision

Adopt a **dual-pattern communication standard** based on consistency and latency requirements:

| Interaction Type | Pattern | Transport | Examples |
|---|---|---|---|
| **Client → Platform** | Synchronous | HTTPS/REST via `helixcart-gateway` | Product search, order creation, stock lookup |
| **Strong-consistency read / validation** | Synchronous | Public Java port now; HTTP/REST client when extracted | Order validating active product & price from Catalog |
| **State change / cross-domain workflow** | Asynchronous | Domain events over Kafka (Phase 4) | `OrderCreated`, `InventoryReserved`, `OrderCancelled`, `OrderShipped` |

### Mandatory Cross-Cutting Rules

1. **Correlation propagation:** Every HTTP request and Kafka event must propagate `X-Correlation-ID` (header or record metadata) for end-to-end tracing.
2. **Idempotency:**
   - Async consumers must be idempotent (deduplicate by `eventId` / `idempotencyKey`).
   - Mutating cross-service HTTP commands introduced in Phase 5 must support an `Idempotency-Key` header.
3. **Resilience & failure bounds:**
   - Synchronous outbound HTTP calls must configure explicit connect/read timeouts, bounded retries (only for idempotent ops), and circuit breakers (e.g., Resilience4j).
   - Async workflows must use exponential backoff retries and route poison messages to a Dead Letter Queue (DLQ).
4. **Transactional Outbox (Phase 4):** Services must persist domain events in the same database transaction as state changes and publish asynchronously—never dual-writing directly to PostgreSQL and Kafka.
5. **Event envelope contract:**
   ```json
   {
     "eventId": "uuid",
     "eventType": "order.created.v1",
     "occurredAt": "2026-12-27T18:00:00Z",
     "correlationId": "uuid",
     "producer": "order",
     "payload": {}
   }
   ```
6. **Backward compatibility & contracts:**
   - Event schemas evolve additively within a major version (`v1`); breaking changes require a new topic/type (`v2`).
   - Synchronous service-to-service APIs adopt consumer-driven contract tests (Spring Cloud Contract or Pact) when services are physically extracted.
7. **Defense-in-depth auth:** During Phases 3–4, downstream APIs continue verifying JWT/RBAC rules directly. Service-to-service calls in Phase 5 add mTLS or signed service tokens (`security-rules.md`).

---

## Consequences

### Positive
- Prevents synchronous call-chain sprawl and cascading outages when services are extracted.
- Gives Phase 4 (Kafka, Saga, DLQ, outbox) a concrete event contract before code is written.
- Keeps existing modular-monolith port calls straightforward to replace with adapters later.

### Negative
- Eventual consistency requires explicit compensation paths (e.g., releasing reserved inventory when payment/confirmation fails).
- Adds schema/versioning discipline and idempotency storage overhead in Phase 4.

---

## References

- `docs/adr/ADR-001-modular-monolith.md`
- `docs/adr/ADR-005-api-gateway-and-service-extraction.md`
- `docs/diagrams/phase3-gateway.md`
- `.rules/module-boundary-rules.md`
- `.rules/testing-policy.md`
