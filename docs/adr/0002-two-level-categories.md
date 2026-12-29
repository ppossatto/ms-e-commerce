# 0002. One category per product, with two category levels

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

A flat list is enough for a small catalog, but it grows into a long menu. A free tree is harder to manage and to show on a phone.

## Decision

- Each product has exactly one category (`product.category_id`, required), of either level.
- A category may have a parent (`parent_id`). Two levels at most: a category with a parent cannot have children.
- Filtering by a parent category includes the products of its subcategories.
- A category is shown in the store if it is `ACTIVE` and it, or one of its shown subcategories, has an `ACTIVE` product.
- Hiding a parent also hides its subcategories from menus and filters. Products stay reachable by search and by link.
- A category with products or subcategories cannot be deleted (409). Deleted products do not count: they lose their category when it is deleted.

## Consequences

- Menus stay short, and queries need no recursion.
- The wireframes need a "Parent category" field in the admin form, and subcategories in the menu and filters (#1, #17).
- A product cannot appear in two categories.
