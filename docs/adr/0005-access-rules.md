# 0005. Public, customer, seller and admin access

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

The store is public, and three roles come from Keycloak.

## Decision

- **Public:** browse categories, products and ratings; manage a guest cart; rate through a signed email link; the Stripe webhook (protected by its signature).
- **`customer`:** own profile, addresses, cards, orders and notifications.
- **`seller`:** own products under `/api/v1/seller/**`, and a read-only view of orders with its products.
- **`admin`:** everything under `/api/v1/admin/**`, categories included.
- Every other path needs the role `customer`, not only a login. A seller also has it. An admin does not, unless it is given.
- The owner is always the JWT `sub`, never a path or body value. A resource of someone else returns 404.
- Only an admin can set or remove the product status `HIDDEN`, so a seller cannot republish a product that an admin hid (ADR 0011).

## Consequences

- Every service validates the JWT itself.
- `SecurityConfig` is the same in every service and holds the rules of `/api/v1/admin/**`, `/api/v1/seller/**` and everything else. The public paths of each service are in `PublicEndpoints`.
- An `admin` does not enter `/api/v1/seller/**`: it manages the products of any seller under `/api/v1/admin/**`.
- Ownership is checked in the use cases, not only in `SecurityConfig`.
- The storefront only returns products with status `ACTIVE`.
