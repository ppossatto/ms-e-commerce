# 0008. Order saga by choreography, with a transactional outbox

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Placing and paying an order changes data in several services, and there is no transaction across them.

## Decision

- Services react to each other's Kafka events. There is no central orchestrator.
- An event is written to an `outbox` table in the same transaction as the data, and published afterwards.
- Delivery is at least once, so an event can be repeated. A consumer first looks at the state of its data: when it already says that there is nothing to do, as the status of a stock reservation does, that is enough. A table of handled event ids is only for the rest, for example sending an email.
- When an event fails because a dependency is down, the consumer waits and tries it again until it works, every 30 seconds at most. The events behind it would fail too.
- With any other error, the event is tried 3 times and goes to the dead letter topic `<topic>.dlt`, with an alert. The consumer goes on with the next one.
- Stock is the exception: it is reserved with a synchronous gRPC call, because the customer needs the answer at once.
- `payment-service` decides by its own state when it receives `order.order-cancelled.v1`: it cancels an unfinished PaymentIntent and refunds one that was charged. The same applies if the charge arrives after the cancellation.

## Consequences

- An event is never lost between the database and Kafka.
- The flow is spread over several services, so traces and diagrams matter.
- A payment made just as the order expires is refunded, not lost.
- A service that publishes nothing, such as `catalog-service` in V1, needs no outbox table yet.
- Diagram: [flow-checkout](../diagrams/flow-checkout.drawio.svg).
