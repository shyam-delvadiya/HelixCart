# HelixCart Roadmap

This directory tracks the evolution of the HelixCart platform across phases.

## Phase Overview

| Phase | Name | Status |
|-------|------|--------|
| 1 | Foundation | ✅ Complete |
| 2 | Core Backend | ✅ Complete |
| 3 | Architecture Evolution | ✅ Complete |
| 4 | Event-Driven Architecture | ✅ Complete |
| 5 | Infrastructure Maturity | ✅ Complete |
| 6 | Observability & Security | ✅ Complete |

---

## Phase 1 — Foundation

**Goal:** Establish the engineering foundation. No features yet — only structure, standards, and skeleton.

**Status:** Complete as of 2026-05-27.

### Objectives
- [x] Repository structure created
- [x] `.rules/` engineering standards documented
- [x] `docs/` structure established
- [x] Spring Boot modular monolith skeleton
- [x] PostgreSQL integration with Flyway migrations
- [x] Redis integration
- [x] Structured JSON logging configured
- [x] Correlation ID filter implemented
- [x] Health and metrics endpoints active
- [x] Dockerfile (multi-stage, non-root)
- [x] Docker Compose for local development
- [x] GitHub Actions CI skeleton
- [x] Initial ADR written (ADR-001: Modular Monolith)
- [x] Git repository initialized with `main` branch protection hook

**Exit Criteria:** The application starts, connects to PostgreSQL and Redis, logs in JSON, exposes health/metrics, and runs in Docker.

**Verification:**
- `./mvnw verify` passes from `services/helixcart-app`.
- `docker build -t helixcart-app:local .` passes from `services/helixcart-app`.
- `GET /actuator/health` returns `UP` for the app container with PostgreSQL and Redis healthy.

---

## Phase 2 — Core Backend

**Goal:** Implement the four core domain modules with full engineering standards.

**Status:** Complete as of 2026-12-27 (see `docs/learnings/phase-2-core-backend.md`).

### Objectives
- [x] Auth module (Zitadel integration, JWT validation, RBAC) — see ADR-004
- [x] Catalog module (products, categories, search) — two-step search, duplicate-name & cycle checks
- [x] Order module (order lifecycle, state machine) — core slice implemented (fulfillment stock deduction deferred to Phase 4)
- [x] Inventory module (stock management, reservations) — optimistic locking & V2 check constraints
- [x] OpenAPI documentation for all modules
- [x] Integration tests with Testcontainers (`HelixCartApplicationTest`, `HelixCartFlowIntegrationTest`)
- [x] ArchUnit tests for module/layer boundaries (`ModuleArchitectureTest`)
- [x] MockMvc security & error-handling tests (`OrderApiSecurityTest`)
- [x] ADRs for key design decisions (ADR-004 written)

**Exit Criteria:** All four modules functional, tested, documented, and observable.

---

## Phase 3 — Architecture Evolution

**Goal:** Extract the API Gateway and begin service boundary definition.

### Objectives
- [x] Spring Cloud Gateway setup (`gateway/helixcart-gateway`, WebFlux)
- [x] JWT validation at gateway layer (issuer + optional audience, config-gated)
- [x] Rate limiting at gateway (Redis-backed `ratelimit` profile + `KeyResolver`)
- [x] Service extraction planning (`ADR-005`)
- [x] Inter-service communication patterns defined (`ADR-007`)
- [x] Spring Boot 4.2.1 / Spring Cloud 2026.0.1 migration (`ADR-006` accepted)

---

## Phase 4 — Event-Driven Architecture

**Goal:** Introduce Kafka and implement event-driven patterns for cross-domain workflows.

### Objectives
- [x] Kafka cluster (local via Docker Compose `--profile messaging`, KRaft single-node)
- [x] Domain events defined and persisted via transactional outbox (ADR-007 envelope, Flyway V3)
- [x] Saga pattern for order workflow (choreography with compensation — see `ADR-008`)
- [x] Dead Letter Queue (DLQ) handling (`helixcart.dlq.events`)
- [x] Idempotency implementation (`processed_events` + `IdempotencyGuard`)
- [x] Retry with exponential backoff (`OutboxRelayService`)

---

## Phase 5 — Infrastructure Maturity

**Goal:** Deploy to Kubernetes with full GitOps workflow.

**Status:** Complete as of 2026-12-29.

### Objectives
- [x] Kubernetes manifests for all services (`infrastructure/kubernetes/base/` and `overlays/dev/`)
- [x] Helm charts (`infrastructure/helm/helixcart-app/` and `infrastructure/helm/helixcart-gateway/`)
- [x] GitHub Actions full CI/CD pipeline (Maven, Docker, OWASP, Semgrep, Trivy, Helm/Kustomize/ArgoCD validation)
- [x] ArgoCD GitOps setup (`infrastructure/argocd/`)
- [x] Horizontal Pod Autoscaler (`autoscaling/v2` for app and gateway)
- [x] Resource limits and requests defined (plus restricted Pod Security & PodDisruptionBudgets)

---

## Phase 6 — Observability & Security

**Goal:** Full production-grade observability and security posture.

**Status:** Complete as of 2026-12-29.

### Objectives
- [x] Prometheus + Grafana dashboards (`observability/prometheus/`, `observability/grafana/`)
- [x] ELK / OpenSearch log aggregation (`observability/logging/fluent-bit.conf`)
- [x] OpenTelemetry distributed tracing (`observability/otel/otel-collector-config.yaml`)
- [x] Alerting rules defined (`observability/prometheus/alerts.yml`)
- [x] Trivy image scan: enforce as hard gate (`exit-code: '1'`, `ignore-unfixed: true`)
- [x] Semgrep SAST: enforce as hard gate (`continue-on-error` removed)
- [x] Security runbooks written (`docs/runbooks/security-incident-response.md`, `docs/runbooks/vulnerability-management.md`)
