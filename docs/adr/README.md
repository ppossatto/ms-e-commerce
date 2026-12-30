# Architecture decision records

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-stock-in-catalog-service.md) | Stock and reservations in catalog-service | Accepted |
| [0002](0002-two-level-categories.md) | One category per product, with two category levels | Accepted |
| [0003](0003-product-images-through-the-service.md) | Product images are uploaded through catalog-service | Accepted |
| [0004](0004-price-in-euro-cents.md) | Prices in integer cents, EUR only | Accepted |
| [0005](0005-access-rules.md) | Public, customer, seller and admin access | Accepted |
| [0006](0006-identity-and-customer-data.md) | Identity in Keycloak, customer data in customer-service | Accepted |
| [0007](0007-card-data-stays-in-stripe.md) | Card data stays in Stripe | Accepted |
| [0008](0008-order-saga-and-outbox.md) | Order saga by choreography, with a transactional outbox | Accepted |
| [0009](0009-kafka-topic-naming.md) | Kafka topic names | Accepted |
| [0010](0010-ratings-in-catalog-service.md) | Ratings in catalog-service | Accepted |
| [0011](0011-hidden-products-and-appeals.md) | Hidden products and seller appeals | Accepted |
| [0012](0012-product-sku-and-deletion.md) | SKU per seller and logical deletion of products | Accepted |
| [0013](0013-schema-registry-and-avro.md) | Schema registry and Avro events | Accepted |
| [0014](0014-contract-testing.md) | Contract testing | Accepted |
| [0015](0015-observability.md) | Observability | Accepted |
| [0016](0016-error-origin.md) | Error origin in the responses | Accepted |
| [0017](0017-rest-api-conventions.md) | REST API conventions | Accepted |
| [0018](0018-grpc-authentication.md) | Authentication of the gRPC calls between services | Accepted |
| [0019](0019-cache-in-valkey.md) | Cache in Valkey | Accepted |
| [0020](0020-seller-applications.md) | Applications to become a seller | Accepted |
