# Observability Stack

Reference configurations for monitoring, alerting, distributed tracing, and log aggregation across `helixcart-app` and `helixcart-gateway`.

## Components

| Directory | Component | Purpose |
|-----------|-----------|---------|
| `prometheus/` | Prometheus | Scrapes `/actuator/prometheus` from both services and `otel-collector:8889`; evaluates availability & runtime alerts in `alerts.yml`. |
| `grafana/` | Grafana | Provisions the `Prometheus` datasource and loads `dashboards/helixcart-overview.json`. |
| `otel/` | OpenTelemetry Collector | Receives OTLP (gRPC `:4317`, HTTP `:4318`), exports metrics for Prometheus (`:8889`), and forwards traces to `OTEL_BACKEND_ENDPOINT`. |
| `logging/` | Fluent Bit → OpenSearch | Ships structured JSON container logs matching `logback-spring.xml` (`timestamp`, `level`, `service`, `correlationId`, `logger`, `message`, `thread`). |

## Instrumenting Services with OpenTelemetry Java Agent

Zero application code changes are required to export traces and correlate logs with trace IDs. Attach the OpenTelemetry Java Agent in container or Kubernetes deployments:

```yaml
env:
  - name: OTEL_SERVICE_NAME
    value: "helixcart-app"
  - name: OTEL_EXPORTER_OTLP_ENDPOINT
    value: "http://otel-collector:4317"
  - name: OTEL_TRACES_EXPORTER
    value: "otlp"
  - name: OTEL_METRICS_EXPORTER
    value: "none" # Micrometer + Prometheus already scrape /actuator/prometheus
  - name: OTEL_LOGS_EXPORTER
    value: "none" # Fluent Bit tails structured JSON stdout logs
```

## Alerts Defined (`prometheus/alerts.yml`)

- **Critical:** `HelixCartServiceDown`, `HelixCartHighErrorRate` (5xx > 5% for 5m)
- **Warning:** `HelixCartHighLatencyP95` (> 1s for 5m), `HelixCartHighJvmHeapUsage` (> 85% for 10m), `HelixCartHikariPoolExhaustion`, `HelixCartHighProcessCpu` (> 85% for 10m)
