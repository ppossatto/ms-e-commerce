# 0012. SKU per seller and logical deletion of products

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Each seller brings its own item codes (SKU), and orders and stock returns keep pointing to a product after it leaves the store.

## Decision

- Products are identified by a UUID. The SKU is only a code for people.
- The SKU is unique per seller: `UNIQUE (seller_id, sku)`.
- The products created by an admin belong to the house seller, "Store". Its fixed id is `00000000-0000-4000-8000-000000000000`, created by the first migration.
- Deleting a product fills `deleted_at`. The row stays, but the product leaves every list and cannot be ordered.
- For the API a deleted product does not exist: every operation answers 404, also for the admin.
- `product.seller_id` is the Keycloak `sub` from the JWT and has **no foreign key** to the `seller` projection. The projection is filled by `customer.seller-approved.v1`, so an approved seller could create a product before the event arrives.

## Consequences

- Two sellers can use the same SKU, so a search by SKU in the admin can return several products.
- Every query must exclude deleted products.
- The store name can be missing for a moment: read it with a `LEFT JOIN`.
- A deleted product keeps its SKU reserved for that seller.
