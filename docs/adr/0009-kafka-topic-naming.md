# 0009. Kafka topic names

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Topics are shared by all services and by ClickHouse, so names must be predictable.

## Decision

- Format: `<service>.<entity>-<event>.v<major>`, for example `order.order-created.v1`.
- A dead letter topic is `<topic>.dlt` (ADR 0008). It is read by people, not by services.
- The event is in the past tense, in lowercase with hyphens.
- Compatible schema changes keep the topic (rule `BACKWARD_TRANSITIVE` in Apicurio, see [0013](0013-schema-registry-and-avro.md)). A breaking change creates `v2`.
- The message key is the id of the aggregate, for example the order id.
- Events carry ids and the `sub`, never names, emails or addresses.

## Consequences

- The owner of an event is visible in its name.
- Events about the same order in one topic keep their order. Order across topics is not guaranteed.
- `payment.refund-failed.v1` becomes `payment.payment-refund-failed.v1` to follow the format (#19).
