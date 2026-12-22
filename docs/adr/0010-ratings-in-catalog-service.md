# 0010. Ratings in catalog-service

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Every product card shows its average rating (#14).

## Decision

- Reviews are a separate aggregate inside `catalog-service`.
- V1 stores a rating from 1 to 5, without text. One per customer and product; rating again replaces it.
- The signed link from the delivery email proves the purchase. Opening the link stores nothing; the customer confirms on the product page.
- Sum and count are kept per product in `product_rating`, apart from `product`.

## Consequences

- Product lists need no call to another service.
- A new rating does not conflict with a seller editing the product.
- Text reviews and the projection of purchases are left for V2.
