# 0008. Order saga by choreography, with a transactional outbox

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Placing and paying an order changes data in several services, and there is no transaction across them.

## Decision

- Services react to each other's Kafka events. There is no central orchestrator.
- An event is written to an `outbox` table in the same transaction as the data, and published afterwards.
- Delivery is at least once. Consumers store handled event ids and skip repeated ones.
- Failed consumption is retried with backoff and then goes to a dead letter topic.
- Stock is the exception: it is reserved with a synchronous gRPC call, because the customer needs the answer at once.
- `payment-service` decides by its own state when it receives `order.order-cancelled.v1`: it cancels an unfinished PaymentIntent and refunds one that was charged. The same applies if the charge arrives after the cancellation.

## Consequences

- An event is never lost between the database and Kafka.
- The flow is spread over several services, so traces and diagrams matter.
- A payment made just as the order expires is refunded, not lost.
- A service that publishes nothing, such as `catalog-service` in V1, needs no outbox table yet.
- Diagram: [flow-checkout](../diagrams/flow-checkout.drawio.svg).
