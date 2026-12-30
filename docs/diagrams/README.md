# Diagrams

Each diagram is one `.drawio.svg` file: GitHub shows it as an image and draw.io edits the same file. Decisions are in [`docs/adr`](../adr/README.md), and the use cases in [`docs/use-cases.md`](../use-cases.md).

- [System context](#system-context)
- [Catalog domain](#catalog-domain)
- [Catalog: browse and search](#catalog-browse-and-search)
- [Catalog: create and update a product](#catalog-create-and-update-a-product)
- [Catalog: hide a product and review an appeal](#catalog-hide-a-product-and-review-an-appeal)
- [Catalog: stock reservation and release](#catalog-stock-reservation-and-release)
- [First login](#first-login)
- [Save a card](#save-a-card)
- [Checkout](#checkout)

## System context

Services, infrastructure, external systems and the protocol of each interaction.

![System context](system-context.drawio.svg)

## Catalog domain

Tables, relations and rules of `catalog-service`. Input for #5.

![Catalog domain](catalog-domain.drawio.svg)

## Catalog: browse and search

Public categories, product list, search and product page.

![Catalog: browse and search](catalog-flow-browse.drawio.svg)

## Catalog: create and update a product

Admin and seller, with images.

![Catalog: create and update a product](catalog-flow-product.drawio.svg)

## Catalog: hide a product and review an appeal

Admin moderation and the answer of the seller.

![Catalog: hide a product and review an appeal](catalog-flow-hidden-product.drawio.svg)

## Catalog: stock reservation and release

gRPC reservation and the events that confirm or release it.

![Catalog: stock reservation and release](catalog-flow-stock.drawio.svg)

## First login

Keycloak login, the first address and the change of the name.

![First login](flow-first-login.drawio.svg)

## Save a card

SetupIntent, Payment Element and webhook.

![Save a card](flow-save-card.drawio.svg)

## Checkout

Order, payment and notification across services.

![Checkout](flow-checkout.drawio.svg)
