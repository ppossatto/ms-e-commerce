# 0006. Identity in Keycloak, customer data in customer-service

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Keycloak knows who the user is. The shop also needs the addresses.

## Decision

- Keycloak keeps credentials, name, email and roles only. No service has a copy of the name to edit: the customer changes it on a page of Keycloak (`kc_action=UPDATE_PROFILE`), like the password. That page shows only the first and last name, not the email.
- The email is the username. It is not verified in V1: with the verification on, Keycloak asks for the password only after it, and the register page has the password fields. Every new account has the role `customer`.
- `customer-service` keeps the addresses, keyed by the Keycloak `sub`. There is no profile in V1, because nothing would be in it (#9).
- The row of a customer is created with its first address. No Keycloak event listener.
- A customer saves 6 addresses at most, and one of them is always the default. The store ships only to Spain in V1.
- `order-service` stores a copy of the shipping address, name and email in each order.

## Consequences

- No custom extension to maintain in Keycloak.
- A user without addresses has no row in `customer-service`.
- After changing the name, the frontend needs a new token to show it.
- Changing or deleting an address does not change past orders.
- Diagram: [flow-first-login](../diagrams/flow-first-login.drawio.svg).
