# ADR-005: API Gateway and Service Extraction Strategy

**Date:** 2026-12-27
**Status:** Accepted

---

## Context

Phase 2 completed the four domain modules (`auth`, `catalog`, `inventory`, `order`) inside `helixcart-app` with ArchUnit-enforced boundaries and Zitadel JWT/RBAC enforcement. Moving into Phase 3, clients should enter through a single edge boundary that centralizes cross-cutting concerns—routing, correlation IDs, JWT verification, and rate limiting—without prematurely splitting the modular monolith into microservices.

---

## Decision

1. Introduce **`gateway/helixcart-gateway`** built on **Spring Cloud Gateway Server WebFlux** (`spring-cloud-dependencies:2025.0.3`, aligned with Spring Boot `3.5.16`).
2. Use the non-deprecated starter `spring-cloud-starter-gateway-server-webflux` and property namespace `spring.cloud.gateway.server.webflux.*`.
3. Centralize edge concerns in the gateway:
   - **Correlation IDs:** `CorrelationIdGlobalFilter` ensures every request carries `X-Correlation-ID` downstream and echoes it back to the caller.
   - **JWT Validation:** Config-gated behind `HELIXCART_GATEWAY_JWT_ENABLED` (default `false` for local/CI without a live Zitadel tenant). Always enforces `iss` validation when `ZITADEL_ISSUER_URI` is set—even alongside `ZITADEL_JWKS_URI`—and supports optional `aud` validation.
   - **Rate Limiting:** Redis-backed `RequestRateLimiter` (configured via `HELIXCART_GATEWAY_RATE_LIMIT_ENABLED` / route filter defaults) keyed by authenticated principal or client IP.
4. Keep **RBAC defense-in-depth** in `helixcart-app` during Phase 3 rather than blindly trusting unauthenticated gateway headers.
5. **Defer physical service extraction** until traffic scaling, independent deployment cadence, or team ownership justifies distributed-systems overhead.

---

## Rationale

- **Non-blocking edge proxy:** Gateway traffic is I/O-bound; WebFlux/Netty handles high concurrency with a small event-loop thread pool.
- **Stable client contract:** External callers hit a single origin regardless of how modules are later split behind `/api/v1/products`, `/api/v1/categories`, `/api/v1/inventory`, and `/api/v1/orders`.
- **Clean extraction path:** Because `helixcart-app` already enforces module boundaries with ArchUnit and stores cross-module IDs as UUIDs (no cross-module JPA entity relations), extracting `catalog`, `inventory`, or `order` later requires only changing the gateway route URI and replacing in-process port calls with HTTP/Kafka adapters.

---

## Extraction Readiness Sequence (Planned Phase 5+)

| Order | Candidate | Trigger | Prerequisite |
|---|---|---|---|
| 1 | `catalog` | High read-to-write ratio requiring independent horizontal scaling | Redis cache wiring + read replica |
| 2 | `inventory` | Contention isolation for reservation hot paths | Event-driven reservations (Phase 4) |
| 3 | `order` | Independent release cadence / fulfillment saga orchestration | Kafka + Saga/DLQ (Phase 4) |

---

## Alternatives Considered

| Option | Pros | Cons |
|---|---|---|
| **Spring Cloud Gateway (WebFlux)** (selected) | Same Spring/Java/Actuator/Security ecosystem; native Redis rate limiter | Shares JVM memory footprint vs Envoy/Nginx |
| **Spring Cloud Gateway (WebMVC)** | Blocking filter model | Less efficient for pure I/O-bound edge proxying |
| **Extract all 4 microservices now** | Independent deploys immediately | Premature network/data consistency complexity before Kafka/observability |

---

## Consequences

- Two independently buildable Maven artifacts now exist: `services/helixcart-app` and `gateway/helixcart-gateway`.
- CI builds, tests, and scans both artifacts.
- Local development can call `helixcart-gateway` on port `8082` (avoiding collision with Zitadel on `8081` and `helixcart-app` on `8080`).

---

## References

- `docs/adr/ADR-001-modular-monolith.md`
- `docs/adr/ADR-004-zitadel-jwt-authentication.md`
- `docs/diagrams/phase3-gateway.md`
- `.rules/module-boundary-rules.md`
