# helixcart-gateway

Phase 3 API Gateway built on **Spring Cloud Gateway Server WebFlux** (`Spring Boot 3.5.16`, `Spring Cloud 2025.0.3`).

## Responsibilities

- Single edge entry point (`:8082`) routing `/api/v1/products/**`, `/api/v1/categories/**`, `/api/v1/inventory/**`, and `/api/v1/orders/**` to `helixcart-app` (with per-module URI overrides for Phase 5 service extraction).
- Propagates and echoes `X-Correlation-ID` on every request/response (`CorrelationIdGlobalFilter`).
- Optional Zitadel JWT validation at the edge (`HELIXCART_GATEWAY_JWT_ENABLED=true`) with enforced `iss` and optional `aud` checks.
- Optional Redis-backed request rate limiting via the `ratelimit` Spring profile.
- Exposes `/actuator/health`, `/actuator/prometheus`, and read-only `/actuator/gateway/routes`.

## Running Locally

```bash
cd gateway/helixcart-gateway
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

With Redis rate limiting enabled:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local,ratelimit
```
