# 0006. Identity in Keycloak, customer data in customer-service

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Keycloak knows who the user is. The shop also needs addresses and preferences.

## Decision

- Keycloak keeps credentials, name, email and roles only.
- The email is the username. It is not verified in V1: with the verification on, Keycloak asks for the password only after it, and the register page has the password fields. Every new account has the role `customer`.
- `customer-service` keeps profile and addresses, keyed by the Keycloak `sub`.
- The profile is created on first access: `GET /api/v1/customers/me` inserts it if missing. No Keycloak event listener.
- `order-service` stores a copy of the shipping address, name and email in each order.

## Consequences

- No custom extension to maintain in Keycloak.
- A user who never opens the store after registering has no profile row.
- Changing an address does not change past orders.
- Diagram: [flow-first-login](../diagrams/flow-first-login.drawio.svg).
