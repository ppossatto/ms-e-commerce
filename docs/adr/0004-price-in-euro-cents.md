# 0004. Prices in integer cents, EUR only

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Amounts go through several services and Stripe, which also works with minor units.

## Decision

- Amounts are `long` in minor units (`BIGINT`), never floating point.
- The currency is stored and sent next to each amount (`CHAR(3)`). V1 accepts only `EUR`.
- Prices and totals are always read from the owner service, never from the client.
- The frontend formats prices as es-ES (`99,90 €`).

## Consequences

- No rounding errors, and the same unit as Stripe.
- Another currency later needs price rules but no change of column types.
