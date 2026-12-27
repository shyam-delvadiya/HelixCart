# Phase 2 Learnings: Core Backend

**Date Completed:** 2026-12-27
**PRs:** #2 (Catalog & Inventory), #3 (Auth / Zitadel), #4 (Order), #5 (Hardening & ArchUnit), #6 (Polish, MockMvc RBAC & Security Patches)

## What Was Built

Phase 2 delivered all four core domain modules inside the modular monolith:

- **Catalog** — Product and category management with pagination, search (two-step ID + `@EntityGraph` fetch to prevent N+1 queries), duplicate-name/slug guards, and multi-level parent cycle detection.
- **Inventory** — Stock management, reservations, releases, `@Version` optimistic locking (`V2__hardening_constraints.sql`), and DB `CHECK` constraints (`quantity_reserved <= quantity_on_hand`, `reorder_threshold >= 0`).
- **Auth** — Zitadel OAuth2 resource server integration (`ADR-004`), JWT role-map conversion (`urn:zitadel:iam:org:project:roles` and project-scoped claims), issuer + optional audience validation, RBAC rules in `SecurityConfig`, and hardened local Zitadel v4 Docker Compose (`identity` profile).
- **Order** — Order aggregate, explicit lifecycle state machine (`PENDING → CONFIRMED/CANCELLED`, `CONFIRMED → SHIPPED/CANCELLED`, `SHIPPED → DELIVERED`), duplicate-line merging, Catalog price snapshotting, Inventory reservation/cancellation release, and two-step paginated search.
- **Verification & Hardening** — `ModuleArchitectureTest` (ArchUnit `1.5.1`), `HelixCartFlowIntegrationTest` (Testcontainers PostgreSQL + Redis + Flyway V1+V2), `OrderApiSecurityTest` (MockMvc exercising real Security filter chain + Zitadel role converter + `GlobalExceptionHandler`), and Surefire failure annotations in CI.

## Key Technical Learnings

### Always Validate JWT `iss` Even When `jwk-set-uri` Is Set
Configuring `NimbusJwtDecoder.withJwkSetUri(...)` without explicitly attaching `JwtValidators.createDefaultWithIssuer(issuerUri)` silently skips `iss` claim verification. Always wire issuer validation explicitly whenever `issuer-uri` is configured.

### Zitadel v4 Local HTTP Gotchas
Running Zitadel Login V2 over plain HTTP (`localhost:8081`) requires:
- Explicit Docker network naming so Traefik service discovery does not break under alternate Compose project names.
- `NODE_ENV=test` on `zitadel-login` to prevent `Secure`-only session cookie rejection on plain HTTP (`zitadel#11019`).
- Dedicated `ZITADEL_SESSION_COOKIE_SECRET` (32+ chars) and the org-qualified bootstrap login username (`helixcart-admin@helixcart.localhost`).

### Two-Step Paginated Collection Fetches
Combining `@EntityGraph` over a collection with Spring Data `Pageable` triggers Hibernate in-memory pagination warnings, while omitting it causes N+1 queries with `open-in-view: false`. Fetching paginated IDs first (`searchIds`) and hydrating via `findWith*ByIdIn` avoids both problems cleanly.

### CI Diagnostics Without Raw Log Downloads
Emitting `::error::` workflow annotations from Surefire XML on test failure makes root causes immediately visible on PR check summaries without digging through large Maven logs or artifacts.

### Dependency Maintenance & EOL Awareness
- Upgraded `org.postgresql:postgresql` from `42.7.11` to `42.7.15` to address `CVE-2026-54291` (channel binding downgrade) and `CVE-2026-134841` (pgjdbc SQL injection).
- Upgraded Spring Boot from `3.5.14` to `3.5.16` (final patch line). Because Spring Boot 3.5 OSS support ended in June 2026, migrating to Spring Boot 4.x should be planned as an explicit ADR in Phase 3.

## Deferred to Follow-Up / Later Phases

- **Redis cache annotations (`@Cacheable`/`@CacheEvict`)**: `RedisConfig` currently uses default `GenericJackson2JsonRedisSerializer` without `JavaTimeModule` / immutable record support. Wire caching only alongside explicit JSON serialization and a Testcontainers cache hit/eviction test.
- **Inventory stock deduction on shipment/delivery**: Handled as part of Phase 4 event-driven Saga/fulfillment.
- **Customer ownership checks on Orders**: Tighten `/api/v1/orders` reads/writes once customer identity records map directly to Zitadel `sub`.
- **Spring Boot 4.x migration**: Dedicated upgrade ADR in Phase 3.
