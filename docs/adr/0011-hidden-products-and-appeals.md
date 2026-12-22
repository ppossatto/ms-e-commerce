# 0011. Hidden products and seller appeals

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Sellers publish without approval, so an admin must be able to remove a product and be sure that it stays removed.

## Decision

- An admin hides a product with a required reason. Only an admin can make it visible again.
- The seller sees the reason, can edit the product, and sends an appeal with an explanation. One pending appeal at a time.
- An admin accepts it (the product becomes `ACTIVE`) or rejects it with a note.
- Appeals are kept as a history in `product_appeal`.
- In V1 the seller sees the decision in the seller area. There is no email, so `catalog-service` still publishes no events.

## Consequences

- An unsafe or illegal product cannot come back without a review.
- It needs new screens for seller and admin, and its own issue (#34).
- Email about the decision later needs an event and an outbox table in `catalog-service`.
- Diagram: [catalog-flow-hidden-product](../diagrams/catalog-flow-hidden-product.drawio.svg).
