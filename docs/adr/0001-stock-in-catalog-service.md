# 0001. Stock and reservations in catalog-service

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Orders must not sell units that do not exist, and the store shows availability next to each product.

## Decision

- `catalog-service` owns stock. There is no separate inventory service for now.
- Stock is a quantity per product: `available = on_hand - reserved`. "Out of stock" is derived, not stored.
- Adding to the cart does not reserve. `order-service` calls gRPC `StockService.Reserve` on "Place order". It is all or nothing.
- A reservation is `PENDING` for 15 minutes (configurable), then `CONFIRMED` (paid) or `RELEASED`.
- **A declined payment does not release the stock.** The customer can try again on the same order until it expires.
- Stock is released when the order is cancelled. `order-service` cancels unpaid orders after 15 minutes. A job in `catalog-service` releases reservations that stay expired for some minutes, as a safety net.
- Cancelling a paid order puts the units back into `on_hand`.
- **An admin changes the stock only with a relative adjustment** (`+5`, `-3`), never with a new total: a total would overwrite a sale made while the form was open. Every adjustment is kept in `stock_adjustment`, with who made it. A repeated `Idempotency-Key` returns the first result.
- `CONFIRMED` is reached only from `PENDING`. Events of different topics can arrive in any order, so an approval for a `RELEASED` reservation is ignored; `payment-service` refunds it (ADR 0008).

## Consequences

- One service fewer to run. Stock can be extracted later behind the same gRPC contract.
- Placing an order needs `catalog-service` to be up.
- Every change locks the row of the stock first (`SELECT ... FOR UPDATE`), so two orders cannot reserve the last unit. With optimistic locking, two orders of the same product would clash and one would fail even with enough units.
- Consumers must be idempotent.
- Diagram: [catalog-flow-stock](../diagrams/catalog-flow-stock.drawio.svg).
