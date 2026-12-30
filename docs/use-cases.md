# Use cases

Every user action from the [wireframes](wireframes/README.md#user-actions-input-for-2), with the use case that covers it. The rows of `catalog` are the scope of #6 and its sub-issues.

| # | Actor | Action | Use case | Service | Issue | Diagram |
|---|---|---|---|---|---|---|
| 1 | Anyone | Browse categories | `ListVisibleCategories` | catalog | #17 | [catalog-flow-browse](diagrams/catalog-flow-browse.drawio.svg) |
| 2 | Anyone | Search, filter, sort and paginate products | `SearchProducts` | catalog | #6 | [catalog-flow-browse](diagrams/catalog-flow-browse.drawio.svg) |
| 3 | Anyone | View a product and its rating | `GetProduct` | catalog | #6, #14 | [catalog-flow-browse](diagrams/catalog-flow-browse.drawio.svg) |
| 4 | Anyone | Add to cart, change quantity, remove item | `ManageCart` | order | #16 | – |
| 5 | Customer | Merge the guest cart on login | `MergeCart`; `GetAvailability` in catalog | order, catalog | #16, #18 | – |
| 6 | Customer | Rate a purchased product | `RateProduct` (email link). Text reviews: **out of scope, V2** | catalog | #14 | – |
| 7 | Customer | Place an order | `PlaceOrder`; `ReserveStock` in catalog | order, catalog | #24, #18 | [flow-checkout](diagrams/flow-checkout.drawio.svg) |
| 8 | Customer | Pay with a saved or new card | `PayOrder` | payment | #25 | [flow-checkout](diagrams/flow-checkout.drawio.svg) |
| 9 | Customer | View orders and order detail | `ListMyOrders`, `GetMyOrder` | order | #19 | – |
| 10 | Customer | Cancel an order until it ships | `CancelOrder`; `ReleaseStock` in catalog; `RefundPayment` in payment | order, catalog, payment | #19, #18 | [catalog-flow-stock](diagrams/catalog-flow-stock.drawio.svg) |
| 11 | Customer | Read notifications, mark as read | `ListNotifications`, `MarkAsRead` | notifications | #26 | – |
| 12 | Customer | Edit profile | Keycloak (`kc_action=UPDATE_PROFILE`), no use case of ours | Keycloak | #28 | [flow-first-login](diagrams/flow-first-login.drawio.svg) |
| 13 | Customer | Manage addresses, set default | `ListAddresses`, `AddAddress`, `UpdateAddress`, `DeleteAddress`, `SetDefaultAddress` | customer | #9 | [flow-first-login](diagrams/flow-first-login.drawio.svg) |
| 14 | Customer | Add and remove saved cards | `SaveCard`, `RemoveCard` | payment | #25 | [flow-save-card](diagrams/flow-save-card.drawio.svg) |
| 15 | Customer | Sign in, sign out, change password | Keycloak, no use case of ours | Keycloak | #4, #28 | [flow-first-login](diagrams/flow-first-login.drawio.svg) |
| 16 | Admin | List, search and filter products | `ListProductsForAdmin` | catalog | #6, #21 | – |
| 17 | Admin | Create, edit and delete products, upload images | `CreateProduct`, `UpdateProduct`, `DeleteProduct`, `AddProductImage`, `RemoveProductImage` | catalog | #6, #7, #21 | [catalog-flow-product](diagrams/catalog-flow-product.drawio.svg) |
| 18 | Admin | Manage categories | `ListCategoriesForAdmin`, `CreateCategory`, `UpdateCategory`, `DeleteCategory` | catalog | #17 | – |
| 19 | Admin | List and filter orders, view detail | `ListOrdersForAdmin`, `GetOrderForAdmin` | order | #19 | – |
| 20 | Admin | Mark an order as shipped or delivered | `ShipOrder`, `DeliverOrder` | order | #19 | – |
| 21 | Admin | Cancel an order until it ships | Same as 10 | order, catalog, payment | #19, #18 | [catalog-flow-stock](diagrams/catalog-flow-stock.drawio.svg) |
| 22 | Customer | Apply to become a seller, resubmit | `GetSellerApplication`, `UploadSellerDocument`, `SubmitSellerApplication` | customer | #20 | – |
| 23 | Admin | Review seller applications | `FindSellerApplications`, `OpenSellerDocument`, `ApproveSeller`, `RejectSeller` | customer | #20 | – |
| 24 | Seller | Create and edit own products, images, stock | Same as 17, limited to own products; `ListMyProducts` | catalog | #21, #7 | [catalog-flow-product](diagrams/catalog-flow-product.drawio.svg) |
| 25 | Seller | View orders with own products | `ListSellerOrders`, `GetSellerOrder` | order | #22 | – |
| 26 | System | Release expired stock reservations | `CancelUnpaidOrders` in order; `ReleaseExpiredReservations` in catalog | order, catalog | #24, #18 | [catalog-flow-stock](diagrams/catalog-flow-stock.drawio.svg) |
| 27 | System | Refund a cancelled paid order | `RefundPayment` | payment | #19 | – |
| 28 | System | Send email and in-app notifications | `NotifyCustomer` | notifications | #26 | [flow-checkout](diagrams/flow-checkout.drawio.svg) |

Not in the wireframes yet: `HideProduct`, `AppealHiddenProduct` and `DecideAppeal` in catalog (#34), see [catalog-flow-hidden-product](diagrams/catalog-flow-hidden-product.drawio.svg).

Two more catalog use cases serve other services instead of a user:

- `ConfirmReservation`: reacts to an approved payment (#18).
- `CreateRatingLinks`: gives notifications-service the signed links for the delivery email (#14).
