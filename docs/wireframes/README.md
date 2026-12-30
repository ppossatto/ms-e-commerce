# Wireframes

Low-fidelity wireframes of the store (issue #1). Each screen exists for **desktop (1440)**, **tablet (768)** and **mobile (390)** unless noted.

- Source: Penpot export attached to the [wireframes-v1 release](https://github.com/ppossatto/ms-e-commerce/releases/tag/wireframes-v1). Pages: `00 Components`, `01 Desktop`, `04 Tablet`, `02 Mobile`, `03 Auth (Keycloak)`, `05 Admin`.
- Images: [`images/`](images/), one PNG per screen and breakpoint, named `<screen>-<breakpoint>.png`. Only the desktop image is shown inline below; the other breakpoints are linked.
- Style: Bootstrap 5.3 grid and spacing, Bootstrap Icons, grays only. Prices in es-ES format (`99,90 €`). UI text in English.

> Endpoints marked **TBD** are not defined in any issue yet; they are decided in #2 and written in the OpenAPI contracts (#3 and each service issue). The ones with an issue number come from that issue.

## Contents

1. [User journeys](#user-journeys)
2. [Shared patterns](#shared-patterns)
3. [Storefront screens](#storefront-screens)
4. [Customer account screens](#customer-account-screens)
5. [Auth (Keycloak theme)](#auth-keycloak-theme)
6. [Admin screens](#admin-screens)
7. [Seller screens](#seller-screens)
8. [Changes compared to the issue](#changes-compared-to-the-issue)
9. [User actions (input for #2)](#user-actions-input-for-2)

## User journeys

**Browse → cart → checkout → payment result → My orders**

`home` → `listing` / `search-results` → `product` → *Add to cart* → `cart` → *Checkout* (guest: `cart-guest-signin` → Keycloak `login` → back to `cart`, possibly `cart-stock-adjusted`) → `checkout` → *Place order* → `payment-result-approved` | `-declined` | `-pending` → `orders` → `order-detail`.

**Cancel an order (customer)**

`orders` → `order-detail` → *Cancel order* → `order-cancel-confirm` → `order-detail-cancelled` (after the refund succeeds).

**Admin creates a product**

`admin-products` → *Add product* → `admin-product-form` → *Save product* → `admin-products`.

**Become a seller (V1: catalog only, #20–#22)**

Footer "Sell with us" → `seller-apply` → *Submit application* → `seller-apply-submitted` → admin `admin-seller-review` → *Approve* (`seller-apply-approved` → sign in again → `seller-products`) or *Reject* (`admin-seller-reject` → `seller-apply-rejected` → *Resubmit application*).

**Admin fulfils an order**

`admin-orders` → `admin-order-detail` → *Mark as shipped* (carrier + tracking) → *Mark as delivered*. Or *Cancel order* → `admin-order-cancel-confirm` → `admin-order-detail-cancelled` / `admin-order-detail-refund-failed`.

## Shared patterns

| Pattern | Component | Where it is shown | Notes |
|---|---|---|---|
| Header (customer / guest) | `nav/header`, `nav/header-mobile` | every storefront screen | Bell with unread count (notifications-service), cart with **units** (order-service, #16), avatar with initials (Keycloak token). Guest: "Sign In". |
| Account menu | `nav/account-dropdown` | `account-menu-open` (desktop, tablet) | My account, Orders, Seller area (only with the `seller` role), Sign out. On mobile the same items are in `menu-open`. |
| Mobile menu and search | `nav/mobile-menu` | `menu-open`, `menu-open-guest`, `search-open` (mobile only) | |
| Loading | `ui/skeleton-card`, `ui/skeleton-line` | example: `listing-loading` | Used on every screen that waits for an API call: skeletons keep the layout of the content they replace. |
| Error (API unreachable, 5xx) | `ui/error-state` | example: `listing-error` | "Something went wrong" + "Try again" (repeats the failed request). Business errors (409, out of stock, payment declined) have their own screens. |
| Empty | `ui/empty-state` | `cart-empty`, `search-empty`, `addresses-empty`, `payment-methods-empty`, `notifications-empty`, `product-no-reviews` | |
| Modal / bottom sheet | — | sign-in prompt, cancel order, address form, category form, filters | Modal on desktop/tablet, bottom sheet or full screen on mobile. |
| Cookies | `nav/cookie-banner`, `nav/cookie-settings` | `home-cookie-banner`, `home-cookie-settings` | Frontend only (consent stored in the browser). |

## Storefront screens

### Home — `home`

![home](images/home-desktop.png) · [tablet](images/home-tablet.png) · [mobile](images/home-mobile.png)

| Data shown | Source |
|---|---|
| Visible categories | catalog-service `GET /api/v1/categories` (#17) |
| Best sellers | order-service `GET /api/v1/best-sellers?limit=4` (#15) + catalog-service batch read `GET /api/v1/products?ids=…` (#15) |
| Featured products | catalog-service, product list (TBD) |
| Testimonials | catalog-service reviews (#14) — selection rule TBD |
| Benefits strip | static |

| Action | Triggers |
|---|---|
| Search | navigation → `search-results` |
| Click category | navigation → `listing` |
| Add to cart | order-service `POST /api/v1/cart/items` (#16) |
| Accept / reject / save cookies | frontend only |

### Listing and search — `listing`, `listing-filters-open`, `search-results`, `search-empty`, `listing-loading`, `listing-error`

![listing](images/listing-desktop.png) · [tablet](images/listing-tablet.png) · [mobile](images/listing-mobile.png)

| Data shown | Source |
|---|---|
| Products (paginated, filtered, sorted) | catalog-service product search (TBD in #3) |
| Filter values (categories, counts) | catalog-service `GET /api/v1/categories` (#17) |
| Rating per product | catalog-service, `ratingAverage` / `reviewCount` on the product (#14) |

| Action | Triggers |
|---|---|
| Filter, sort, paginate | catalog-service product search with query parameters (TBD) |
| Add to cart | order-service `POST /api/v1/cart/items` (#16) |
| Try again (error) | repeats the product search |

### Product — `product`, `product-out-of-stock`, `product-no-reviews`

![product](images/product-desktop.png) · [tablet](images/product-tablet.png) · [mobile](images/product-mobile.png)

| Data shown | Source |
|---|---|
| Product (name, price, images, description, availability) | catalog-service `GET /api/v1/products/{id}` (TBD in #3); images from RustFS (#7); availability from stock (#18) |
| Reviews | catalog-service `GET /api/v1/products/{id}/reviews` (#14) |

| Action | Triggers |
|---|---|
| Add to cart (disabled when out of stock) | order-service `POST /api/v1/cart/items` (#16) |
| See all reviews | catalog-service `GET /api/v1/products/{id}/reviews` (#14), next page |

**Not drawn yet:** the "Write a review" entry point and form for a customer with a purchase (catalog-service `POST /api/v1/products/{id}/reviews`, #14).

### Cart — `cart`, `cart-empty`, `cart-stock-adjusted`, `cart-guest-signin`

![cart](images/cart-desktop.png) · [tablet](images/cart-tablet.png) · [mobile](images/cart-mobile.png)

| Data shown | Source |
|---|---|
| Cart items, quantities, totals | order-service `GET /api/v1/cart` (#16); product data from catalog-service batch read |
| Capped quantities after login | order-service `POST /api/v1/cart/merge` response (#16) |

| Action | Triggers |
|---|---|
| Change quantity | order-service `PATCH /api/v1/cart/items/{productId}` (#16) |
| Remove item | order-service `DELETE /api/v1/cart/items/{productId}` (#16) |
| Checkout (guest) | sign-in prompt → Keycloak login → `POST /api/v1/cart/merge` (#16) |
| Checkout (customer) | navigation → `checkout` |

### Checkout — `checkout`

![checkout](images/checkout-desktop.png) · [tablet](images/checkout-tablet.png) · [mobile](images/checkout-mobile.png)

| Data shown | Source |
|---|---|
| Saved addresses | customer-service `GET /api/v1/customers/me/addresses` (#9) |
| Saved cards | payment-service (TBD) |
| Order summary | order-service `GET /api/v1/cart` (#16) |

| Action | Triggers |
|---|---|
| Use a new address | form in the checkout; whether it is also saved to customer-service (#9) is TBD |
| Use a new card | Stripe Payment Element → payment-service (TBD) |
| Place order | order-service create order (TBD) → stock reservation in catalog-service for 15 min (#18) → payment in payment-service (TBD) |

### Payment result — `payment-result-approved`, `payment-result-declined`, `payment-result-pending`

![payment result](images/payment-result-approved-desktop.png) · [declined](images/payment-result-declined-desktop.png) · [pending](images/payment-result-pending-desktop.png)

| Data shown | Source |
|---|---|
| Order number and status | order-service `GET /api/v1/orders/me/{id}` (#19) |

| Action | Triggers |
|---|---|
| View order | navigation → `order-detail` |
| Try again (declined) | payment-service, retry the payment of the same order while the stock reservation is valid (TBD in #2) |
| Back to cart / Continue shopping | navigation |

Events behind it: payment approved/declined (payment-service) → order status and stock reservation (#18) → email and in-app notification (notifications-service).

### Notifications — `notifications-open` (desktop, tablet), `notifications` (mobile), `notifications-empty`

![notifications](images/notifications-open-desktop.png) · [tablet](images/notifications-open-tablet.png) · [mobile](images/notifications-mobile.png)

| Data shown | Source |
|---|---|
| Notifications and unread count | notifications-service, list + SSE stream (TBD) |

| Action | Triggers |
|---|---|
| Open a notification | mark as read (TBD) + navigation to the related order |
| Mark all as read | notifications-service (TBD) |

### Content — `faq`, `privacy-policy`, `terms-of-use`, `legal-notice`

Static pages, no backend. Legal texts are placeholders and must be reviewed before going live.

## Customer account screens

All require the `customer` role. The customer is always taken from the JWT `sub`.

### Profile — `account`, `account-menu-open`

![account](images/account-desktop.png) · [tablet](images/account-tablet.png) · [mobile](images/account-mobile.png)

| Data shown | Source |
|---|---|
| Name, email | Keycloak token |

| Action | Triggers |
|---|---|
| Save changes | redirect to Keycloak `kc_action=UPDATE_PROFILE` (ADR 0006) |
| Change password | redirect to Keycloak `kc_action=UPDATE_PASSWORD` |
| Sign out | Keycloak logout |

### Addresses — `addresses`, `addresses-empty`, `address-form-open` (desktop, tablet), `address-form` (mobile)

![addresses](images/addresses-desktop.png) · [form](images/address-form-open-desktop.png) · [mobile form](images/address-form-mobile.png)

| Data shown | Source |
|---|---|
| Saved addresses and default | customer-service `GET /api/v1/customers/me/addresses` (#9) |

| Action | Triggers |
|---|---|
| Add address | customer-service `POST /api/v1/customers/me/addresses` (#9) |
| Edit address | customer-service `PUT /api/v1/customers/me/addresses/{id}` (#9) |
| Remove address | customer-service `DELETE /api/v1/customers/me/addresses/{id}` (#9) |
| Set as default | customer-service `PUT /api/v1/customers/me/addresses/{id}/default` (#9) |

At most 6 addresses. Form fields: address name, full name, phone, street and number, floor/door (optional), postal code, city, province, country, "Set as default address".

### Payment methods — `payment-methods`, `payment-methods-empty`

![payment methods](images/payment-methods-desktop.png) · [tablet](images/payment-methods-tablet.png) · [mobile](images/payment-methods-mobile.png)

| Data shown | Source |
|---|---|
| Saved cards (brand, last4, expiry, default) | payment-service (TBD) |

| Action | Triggers |
|---|---|
| Add card | Stripe Payment Element → payment-service stores `pm_…` (TBD) |
| Remove card | payment-service (TBD) |

### My orders — `orders`, `order-detail`, `order-detail-shipped`, `order-detail-cancelled`, `order-cancel-confirm`

![orders](images/orders-desktop.png) · [detail](images/order-detail-desktop.png) · [cancel](images/order-cancel-confirm-desktop.png)

| Data shown | Source |
|---|---|
| Orders (paginated) | order-service `GET /api/v1/orders/me` (#19) |
| Order detail, status history, tracking, refund | order-service `GET /api/v1/orders/me/{id}` (#19) |

| Action | Triggers |
|---|---|
| Cancel order (until shipped) | order-service `POST /api/v1/orders/me/{id}/cancel` (#19) → event `order.order-cancelled.v1` → refund in payment-service, stock released/restocked in catalog-service, email + in-app notification |
| Track package | external carrier link |

## Auth (Keycloak theme)

`login`, `register`, `forgot-password` (page `03 Auth (Keycloak)`). Implemented as a Keycloak login theme, not in Angular. Entry points: "Sign In" in the header, `cart-guest-signin`, `menu-open-guest`.

## Admin screens

All require the `admin` role.

### Products — `admin-products`, `admin-product-form`

![admin products](images/admin-products-desktop.png) · [form](images/admin-product-form-desktop.png)

| Data shown | Source |
|---|---|
| Products with category, seller, price, stock, status | catalog-service admin product list (TBD in #3), `sellerId` + store name from the seller projection (#21) |
| Categories for the select | catalog-service `GET /api/v1/admin/categories` (#17) |

| Action | Triggers |
|---|---|
| Search, filter by category/status/seller | catalog-service admin product list (TBD), `sellerId` filter (#21) |
| Save product | catalog-service create/update product (TBD in #3) |
| Upload images | catalog-service → RustFS (#7) |

### Categories — `admin-categories`, `admin-category-new`

![admin categories](images/admin-categories-desktop.png) · [new](images/admin-category-new-desktop.png)

| Data shown | Source |
|---|---|
| Categories with status and product count | catalog-service `GET /api/v1/admin/categories` (#17) |

| Action | Triggers |
|---|---|
| Create / edit | catalog-service `POST` / `PUT /api/v1/admin/categories/{id}` (#17) |
| Delete (blocked with products → 409) | catalog-service `DELETE /api/v1/admin/categories/{id}` (#17) |

### Orders — `admin-orders`, `admin-order-detail`, `admin-order-cancel-confirm`, `admin-order-detail-cancelled`, `admin-order-detail-refund-failed`

![admin orders](images/admin-orders-desktop.png) · [detail](images/admin-order-detail-desktop.png) · [refund failed](images/admin-order-detail-refund-failed-desktop.png)

| Data shown | Source |
|---|---|
| Orders (filters: status, period, search) | order-service `GET /api/v1/admin/orders` (#19) |
| Order detail, status history, refund status | order-service `GET /api/v1/admin/orders/{id}` (#19) |
| Customer name and email | copy in the order (order-service) |

| Action | Triggers |
|---|---|
| Mark as shipped (carrier, tracking) | order-service `POST /api/v1/admin/orders/{id}/ship` (#19) → `order.order-shipped.v1` → notification |
| Mark as delivered | order-service `POST /api/v1/admin/orders/{id}/deliver` (#19) → `order.order-delivered.v1` → notification, review eligibility (#14) |
| Cancel order (until shipped) | order-service `POST /api/v1/admin/orders/{id}/cancel` (#19) → same flow as the customer cancel |

Refund status `PENDING` is not drawn: same layout as `admin-order-detail-cancelled`, with the `Pending` badge and no refund id/date. A failed refund is retried automatically in payment-service; there is no manual retry button.

### Sellers — `admin-sellers`, `admin-seller-review`, `admin-seller-reject`

![admin sellers](images/admin-sellers-desktop.png) · [review](images/admin-seller-review-desktop.png) · [reject](images/admin-seller-reject-desktop.png)

| Data shown | Source |
|---|---|
| Applications (filters: status, search) | customer-service `GET /api/v1/admin/seller-applications` (#20) |
| Application data, documents, history | customer-service `GET /api/v1/admin/seller-applications/{id}` (#20) |

| Action | Triggers |
|---|---|
| View document | customer-service `GET .../{id}/documents/{type}` → presigned RustFS URL that downloads the file (#20) |
| Approve | customer-service `POST .../{id}/approve` → Keycloak role `seller` + `customer.seller-approved.v1` → catalog projection (#21), email + in-app |
| Reject (reason required) | customer-service `POST .../{id}/reject` → `customer.seller-rejected.v1` → email + in-app |

## Seller screens

Storefront (customer role): `seller-apply`, `seller-apply-submitted`, `seller-apply-rejected`, `seller-apply-approved`. Back office (`seller` role, page `05 Admin`): `seller-products`, `seller-product-form`, `seller-orders`, `seller-order-detail`. V1 is catalog only: the store still sells, ships and refunds.

![seller apply](images/seller-apply-desktop.png) · [submitted](images/seller-apply-submitted-desktop.png) · [rejected](images/seller-apply-rejected-desktop.png) · [seller products](images/seller-products-desktop.png) · [seller orders](images/seller-orders-desktop.png) · [seller order](images/seller-order-detail-desktop.png)

| Data shown | Source |
|---|---|
| Own application and status | customer-service `GET /api/v1/sellers/me/application` (#20) |
| Own products | catalog-service `GET /api/v1/seller/products` (#21) |
| Orders with own products, own items only, no customer data | order-service `GET /api/v1/seller/orders`, `GET /api/v1/seller/orders/{id}` (#22) |

| Action | Triggers |
|---|---|
| Submit / resubmit application | customer-service `POST /api/v1/sellers/me/application` (#20) |
| Upload document | customer-service `PUT /api/v1/sellers/me/application/documents/{type}`, before the submit → private RustFS bucket (#20) |
| Create / edit own product, images, stock | catalog-service `/api/v1/seller/products/**` (#21); owner taken from the JWT |

## Changes compared to the issue

- **Added:** seller role (#20–#22), admin categories (#17), FAQ, legal pages, cookie banner/settings, mobile menu and search, account dropdown, order cancellation and refund screens (#19), loading and error patterns.
- **Changed:** the admin order overview is not read only; the admin ships, delivers and cancels orders (#19).
- **Deferred:** favorites/wishlist (V2).

## User actions (input for #2)

| # | Actor | Action | Service |
|---|---|---|---|
| 1 | Anyone | Browse categories | catalog |
| 2 | Anyone | Search, filter, sort and paginate products | catalog |
| 3 | Anyone | View a product and its reviews | catalog |
| 4 | Anyone | Add to cart, change quantity, remove item | order |
| 5 | Customer | Merge the guest cart on login | order (stock from catalog over gRPC) |
| 6 | Customer | Write a review after a purchase (screen not drawn yet) | catalog |
| 7 | Customer | Place an order (reserves stock) | order, catalog |
| 8 | Customer | Pay with a saved or new card | payment (Stripe) |
| 9 | Customer | View orders and order detail | order |
| 10 | Customer | Cancel an order until it ships (automatic refund) | order, payment, catalog |
| 11 | Customer | Read notifications, mark as read | notifications |
| 12 | Customer | Edit profile | customer |
| 13 | Customer | Add, edit, remove addresses, set default | customer |
| 14 | Customer | Add and remove saved cards | payment |
| 15 | Customer | Change password, sign in, sign out | Keycloak |
| 16 | Admin | List, search and filter products | catalog |
| 17 | Admin | Create and edit products, upload images | catalog (RustFS) |
| 18 | Admin | Manage categories | catalog |
| 19 | Admin | List and filter orders, view detail | order |
| 20 | Admin | Mark an order as shipped / delivered | order |
| 21 | Admin | Cancel an order until it ships | order, payment, catalog |
| 22 | Customer | Apply to become a seller (data + documents), resubmit after rejection | customer (RustFS) |
| 23 | Admin | Review seller applications, view documents, approve or reject | customer (Keycloak Admin API) |
| 24 | Seller | Create and edit own products, images and stock | catalog |
| 25 | Seller | List and view orders with own products (own items only) | order |
| 26 | System | Release expired stock reservations | catalog |
| 27 | System | Refund a cancelled paid order, with retries | payment |
| 28 | System | Send email and in-app notifications on order and seller events | notifications |
