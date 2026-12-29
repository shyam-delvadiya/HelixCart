# ADR-006: Spring Boot 4.x and Spring Cloud 2026.0 Migration Plan

**Date:** 2026-12-27 (implemented 2026-12-29)
**Status:** Accepted

---

## Context

Both `services/helixcart-app` and `gateway/helixcart-gateway` ran on **Spring Boot `3.5.16`** and **Spring Cloud `2025.0.3`** (Northfields). Free open-source support for both release lines ended on **2026-06-30**. Meanwhile, **Spring Boot `4.2.1`** and **Spring Cloud `2026.0.1`** (Paddington) are generally available and actively patched (Boot 4.2 OSS support through **2027-12-31**).

Staying on Boot 3.5.x left 18 unpatched CVSS ≥ 7.0 findings in `spring-core-6.2.19.jar` and `spring-security-*-6.5.11.jar` in the OWASP Dependency Check scan, with no OSS patches available on the 6.2.x / 6.5.x branches.

---

## Decision

Keep Phase 3 gateway bootstrapping on Boot `3.5.16` + Spring Cloud `2025.0.3` for stability and parity with `helixcart-app`, and execute a dedicated, isolated migration PR (**PR #12**) to **Spring Boot `4.2.1` + Spring Cloud `2026.0.1`** with the following changes:

1. **Parent & BOM upgrade:**
   - `spring-boot-starter-parent`: `3.5.16` → `4.2.1`
   - `spring-cloud-dependencies`: `2025.0.3` → `2026.0.1`
   - Removed legacy Boot 3 pins (`<flyway.version>`, `<testcontainers.version>`, `<netty.version>`, `<tomcat.version>`, and explicit `postgresql` version) so Boot 4.2.1 manages Netty 4.2.x, Tomcat 11.0.x, Jackson 3.x, Hibernate 7.x, JUnit 6.x, and Testcontainers 2.0.5+.
2. **Ecosystem dependency alignment:**
   - `springdoc-openapi-starter-webmvc-ui`: `2.8.17` → `3.3.1`
   - `logstash-logback-encoder`: `7.4` → `9.0` (Jackson 3 native)
   - `archunit-junit5`: `1.5.1` → `archunit-junit6:1.5.1`
3. **Modular starters & code migration:**
   - `spring-boot-starter-web` → `spring-boot-starter-webmvc`
   - `spring-boot-starter-oauth2-resource-server` → `spring-boot-starter-security-oauth2-resource-server`
   - `flyway-core` → `spring-boot-starter-flyway` (keeping `flyway-database-postgresql`)
   - `spring-kafka` → `spring-boot-starter-kafka`
   - Test starters: `spring-boot-starter-webmvc-test`, `spring-boot-starter-webflux-test`, and `spring-boot-starter-security-test`
   - Jackson 3: `OutboxEventWriterAdapter` migrated to `tools.jackson.databind.json.JsonMapper` and `tools.jackson.core.JacksonException`; `RedisConfig` migrated to `GenericJacksonJsonRedisSerializer.builder().build()`
   - Slice/container tests: `OrderApiSecurityTest` updated to `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest`; `HelixCartApplicationTest` and `HelixCartFlowIntegrationTest` updated to non-generic `org.testcontainers.postgresql.PostgreSQLContainer`
   - Properties: `management.metrics.export.prometheus.enabled` updated to `management.prometheus.metrics.export.enabled`
4. **Hard CI gate validation:**
   - Confirm `Build & Test`, `Build & Test (Gateway)`, `Semgrep`, `OWASP`, and `Trivy` all pass on both `helixcart-app` and `helixcart-gateway`.

---

## Consequences

- Returns both `helixcart-app` and `helixcart-gateway` to active free OSS security support (Boot 4.2.x through 2027-12-31).
- Eliminates EOL Spring Framework 6.2.x and Spring Security 6.5.x CVEs legitimately without suppressing real vulnerabilities in `owasp-suppressions.xml`.
- Decouples the major framework upgrade from gateway bootstrapping and keeps the migration cleanly isolated and revertible.
