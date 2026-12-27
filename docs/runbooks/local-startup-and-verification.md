# Runbook: Local Startup and Verification

**Service:** helixcart-app
**Last Updated:** 2026-12-27

## Purpose

Start the HelixCart stack locally and verify that the application can connect to PostgreSQL and Redis, expose health checks, publish Prometheus metrics, serve OpenAPI documentation, and optionally run Zitadel v4 locally for JWT/RBAC testing.

## Prerequisites

- Java 21
- Docker and Docker Compose
- Repository checked out locally

## Steps

1. Start local infrastructure:

   ```bash
   docker compose -f infrastructure/docker/docker-compose.yml up -d
   ```

2. Optional: start local identity provider (Zitadel v4 + Login V2 + Traefik):

   ```bash
   cp services/helixcart-app/.env.example services/helixcart-app/.env
   docker compose -f infrastructure/docker/docker-compose.yml \
     --env-file services/helixcart-app/.env \
     --profile identity up -d
   ```

   Zitadel console is available at:
   `http://localhost:8081/ui/console?login_hint=helixcart-admin@helixcart.localhost`
   Zitadel Login V2 is available at `http://localhost:8081/ui/v2/login`.

   Default local bootstrap credentials (from `ZITADEL_FIRSTINSTANCE_ORG_NAME=HelixCart` and `ZITADEL_EXTERNALDOMAIN=localhost`):

   ```text
   username: helixcart-admin@helixcart.localhost
   password: HelixCart123!
   ```

   These credentials are local development placeholders only. Override them with
   `ZITADEL_ADMIN_USERNAME`, `ZITADEL_ADMIN_PASSWORD`, `ZITADEL_ADMIN_EMAIL`, and
   `ZITADEL_SESSION_COOKIE_SECRET` in `services/helixcart-app/.env` **before**
   the first start. `ZITADEL_FIRSTINSTANCE_*` and `ZITADEL_DEFAULTINSTANCE_*`
   variables are applied only during initial DB bootstrap — changing them later
   requires updating in the Console/API or resetting volumes (`down -v`).

   The password must meet Zitadel's default complexity policy (8+ characters with
   uppercase, lowercase, digit, and symbol), otherwise initialization fails
   and leaves a partial migration in PostgreSQL that must be reset with `down -v`.

   Do not bookmark generated login URLs containing an `authRequest` value. Those
   links are one-time flow URLs and return an error after the backing auth
   request expires or the local Zitadel data is reset. Start from the console URL
   instead.

3. Optional: start local Kafka (KRaft, single-node without ZooKeeper) for Phase 4 outbox relay:

   ```bash
   docker compose -f infrastructure/docker/docker-compose.yml --profile messaging up -d
   ```

   Set `HELIXCART_KAFKA_ENABLED=true` in `services/helixcart-app/.env` to activate
   `KafkaEventPublisher` and the scheduled `OutboxRelayService` polling
   `outbox_events` and publishing to `helixcart.order.events` (DLQ:
   `helixcart.dlq.events`). When disabled (default), domain events are still
   persisted atomically in PostgreSQL as `PENDING`.

4. Run the application:

   ```bash
   cd services/helixcart-app
   cp -n .env.example .env
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```

   The `local` profile automatically imports `optional:file:.env[.properties]`.

5. Build the production image:

   ```bash
   cd services/helixcart-app
   docker build -t helixcart-app:local .
   ```

## Verification

Health must return `UP` and include healthy `db` and `redis` components:

```bash
curl http://localhost:8080/actuator/health
```

Metrics must be available:

```bash
curl http://localhost:8080/actuator/prometheus
```

OpenAPI documentation must be available:

```bash
curl http://localhost:8080/api-docs
```

Zitadel OpenID discovery and JWKS must be available when the identity profile is
running:

```bash
curl http://localhost:8081/.well-known/openid-configuration
curl http://localhost:8081/oauth/v2/keys
```

When enabling JWT validation with `HELIXCART_AUTH_JWT_ENABLED=true`:

1. In the Zitadel Console, create a **Project** (e.g. `HelixCart`) and enable
   **Assert Roles on Authentication**.
2. Add project roles: `ADMIN` and `CUSTOMER`.
3. Create an **Application** under that project:
   - Set **Token Settings → Auth Token Type** to **JWT** (otherwise Zitadel issues
     opaque tokens that fail resource-server validation).
   - Enable **Development Mode** if using `http://localhost` redirect URIs.
4. Grant `ADMIN` or `CUSTOMER` roles to your test users under **Authorizations**.
5. Confirm your app uses the matching role claim:
   - Default: `urn:zitadel:iam:org:project:roles`
   - Project-scoped (if enabled): `urn:zitadel:iam:org:project:<projectId>:roles`
6. Optionally set `HELIXCART_AUTH_AUDIENCE` to your Zitadel project ID to enforce
   `aud` claim validation. Issuer (`iss`) validation is always enforced when
   `ZITADEL_ISSUER_URI` is set, even alongside `ZITADEL_JWKS_URI`.

When the `messaging` profile is running, verify Kafka broker readiness:

```bash
docker exec helixcart-kafka /opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:9092 | head -n 5
```

## Rollback

Stop the application process with `Ctrl+C`, then stop local infrastructure:

```bash
docker compose -f infrastructure/docker/docker-compose.yml down
```

Use `down -v` only when local PostgreSQL, Redis, Zitadel, or Kafka data should be deleted.

## Escalation

If health is not `UP`, check application logs first. Common causes are Docker not running, ports `5432`, `6379`, `8080`, `8081`, or `9092` already being used, or local `.env` values not matching Docker Compose credentials. If Zitadel returns `Instance not found`, confirm you are accessing it via `http://localhost:8081` (not `127.0.0.1:8081`). If Login V2 fails to persist sessions over plain HTTP, verify `NODE_ENV=test` is set on `zitadel-login`.
