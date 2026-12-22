# 0007. Card data stays in Stripe

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Handling card numbers would bring our services into the scope of PCI DSS card storage.

## Decision

- The frontend collects cards with the Stripe Payment Element.
- `payment-service` stores only Stripe ids (`cus_...`, `pm_...`), brand, last4 and expiry, keyed by the `sub`.
- A card is saved with a SetupIntent and stored after the signed webhook `setup_intent.succeeded`.
- Webhooks are idempotent by Stripe event id.

## Consequences

- A database leak exposes no card numbers.
- A new card appears after the webhook, so the page has to wait for it.
- The webhook must be reachable through SafeLine and Traefik without a JWT, and its body must not be modified.
- Diagram: [flow-save-card](../diagrams/flow-save-card.drawio.svg).
