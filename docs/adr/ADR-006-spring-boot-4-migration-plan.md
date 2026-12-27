# ADR-006: Spring Boot 4.x and Spring Cloud 2026.0 Migration Plan

**Date:** 2026-12-27
**Status:** Proposed

---

## Context

Both `services/helixcart-app` and `gateway/helixcart-gateway` run on **Spring Boot `3.5.16`** and **Spring Cloud `2025.0.3`** (Northfields). Free open-source support for both release lines ended on **2026-06-30**. Meanwhile, **Spring Boot `4.2.x`** and **Spring Cloud `2026.0.x`** (Paddington) are generally available and actively patched.

Staying indefinitely on Boot 3.5.x means accumulating unpatched transitive CVEs (as already seen in the warn-only OWASP Dependency Check step).

---

## Decision

Keep Phase 3 gateway bootstrapping on Boot `3.5.16` + Spring Cloud `2025.0.3` for stability and parity with `helixcart-app`, and execute a dedicated, isolated migration PR to **Spring Boot `4.2.x` + Spring Cloud `2026.0.x`** with the following checklist:

1. **Parent & BOM upgrade:**
   - `spring-boot-starter-parent`: `3.5.16` → `4.2.x`
   - `spring-cloud-dependencies`: `2025.0.3` → `2026.0.x`
2. **Ecosystem dependency alignment:**
   - `springdoc-openapi-starter-webmvc-ui`: `2.8.17` → `3.x` (Spring Boot 4 compatible line)
   - `archunit-junit5`: `1.5.1` → `archunit-junit6:1.5.1` (if Boot 4 pulls JUnit 6 Platform)
   - Review `owasp-suppressions.xml` and remove any suppressions resolved by Boot 4's managed Tomcat/Netty/Jackson versions.
3. **Configuration & starter migration:**
   - Run with `spring-boot-properties-migrator` temporarily to surface renamed properties.
   - Verify Spring Security 7, Hibernate 7, Jackson 3, and Flyway auto-configuration behavior against Testcontainers (`HelixCartFlowIntegrationTest` and `OrderApiSecurityTest`).
4. **Hard CI gate validation:**
   - Confirm `Build & Test`, `Semgrep`, `OWASP`, and `Trivy` all pass on both `helixcart-app` and `helixcart-gateway`.

---

## Consequences

- Decouples architectural evolution (introducing the gateway) from a major framework upgrade, keeping PRs small and easily revertible.
- Provides a clear, time-boxed path back onto free OSS security support before Phase 6 promotes OWASP/Semgrep/Trivy to hard CI gates.
