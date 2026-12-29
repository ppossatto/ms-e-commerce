# 0015. Observability

- **Status:** Accepted
- **Date:** 2026-12-23
- **Issue:** #12

## Context

A purchase crosses several services through REST, gRPC and Kafka. When something fails, we need to follow that request, read its logs and be told about it, without opening each service.

## Decision

Each tool has one role:

| Signal | Path | Stored in |
|---|---|---|
| Metrics | Prometheus reads `/actuator/prometheus` of each service | Prometheus |
| Traces | service → OTLP → OpenTelemetry Collector | Tempo |
| Logs | service → OTLP → OpenTelemetry Collector | Loki |
| CPU, memory and disk | node_exporter (machine) and cAdvisor (containers, no disk), read by Prometheus | Prometheus |

Grafana shows everything and sends the alerts to ntfy.

- **Traces:** Micrometer Tracing with OpenTelemetry. The trace follows the request through gRPC and Kafka. `datasource-micrometer` adds one span per database query, without the parameter values, because Spring Boot does not create database spans.
- **Logs:** Spring Boot exports logs but does not read them from Logback. The OpenTelemetry Logback appender does it. It is published only as `-alpha`. If it breaks, the logs are still in the console of each container.
- **Metrics only through Prometheus.** The export of metrics over OTLP is disabled, otherwise every metric would exist twice.
- **Export is off by default.** It starts when `OTEL_EXPORTER_OTLP_ENDPOINT` is set, so tests and a service alone need nothing else. If the collector is down, the service keeps working.
- **Sampling:** 100% in the `local` profile, 10% elsewhere, changed with `TRACING_SAMPLING_PROBABILITY`. The first service decides and the others follow. Logs are never sampled.
- **No traces for the actuator:** health checks and Prometheus would fill Tempo.
- **Fixed HTTP port per service,** listed in `docs/services.md`, so that Prometheus finds each one and all can run on one machine.
- **Retention:** 5 days for metrics, logs and traces.

Alerts, in `infra/observability/grafana/provisioning/alerting/rules.yaml`:

| Alert | Condition | During |
|---|---|---|
| Service down | it does not answer Prometheus | 1 min |
| HTTP 5xx | more than 5% of the requests of a service | 5 min |
| Dependency errors ([0016](0016-error-origin.md)) | more than 5 of the same dependency in 5 minutes, per service | 1 min |
| Dead letters ([0008](0008-order-saga-and-outbox.md)) | any event sent to a dead letter topic in the last 10 minutes, per service | at once |
| CPU, machine or container | more than 80% | 5 min |
| Memory, machine or container | more than 85% | 5 min |
| Disk, machine | more than 85% used | 10 min |

For a container, the percentage is of its own limit, or of the machine when it has no limit.

## Consequences

- Eight more containers. Locally they start only with `docker compose --profile observability`.
- In DEV and PROD only Grafana is public, behind Traefik and SafeLine. The Collector, Tempo, Loki and Prometheus have no authentication. cAdvisor reads the Docker socket. The phone needs to reach ntfy: publish it only with its access control enabled.
- Prometheus, Grafana and ntfy run on the same machine as the services. If the whole machine stops, no alert is sent.
- The Logback appender and Spring Boot must use the same version of `opentelemetry-api`. Upgrade them together.
- cAdvisor comes from `ghcr.io/google/cadvisor`, because its current images are not on Docker Hub.
- Never log personal data, card data or tokens: Loki keeps every line for 5 days.
