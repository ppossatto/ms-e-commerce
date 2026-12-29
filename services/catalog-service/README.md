# catalog-service

Products, categories, stock and product images of the store.

| Interface | Port | Contract |
|---|---|---|
| REST: storefront (public) and admin (role `admin`) | 8081 | [`catalog-v1.yaml`](../../contracts/openapi/catalog-v1.yaml) |
| gRPC: `StockService`, only for order-service | 9081 | [`stock.proto`](../../contracts/proto/ppossatto/catalog/v1/stock.proto) |
| Kafka, consumes `payment.payment-approved.v1` | – | [`PaymentApproved`](../../contracts/avro/payment/payment.payment-approved.v1.avsc) |
| Kafka, consumes `order.order-cancelled.v1` | – | [`OrderCancelled`](../../contracts/avro/order/order.order-cancelled.v1.avsc) |

It owns the schema `catalog_svc` in Postgres and the bucket `catalog` in RustFS. Valkey is only a cache: the service
also works without it.

## Run it

From the root of the repository:

```bash
./scripts/create-env.sh                      # first time only
(cd infra && docker compose up -d)
./scripts/run-local.sh catalog-service
```

Then open Swagger UI, http://localhost:8081/swagger-ui.html:

1. *Authorize*, and log in as `admin@example.com` with the password `admin`.
2. Create a category with the status `ACTIVE`: `POST /api/v1/admin/categories`.
3. Create a product in it: `POST /api/v1/admin/products`. It starts as a draft.
4. Upload an image: `POST /api/v1/admin/products/{productId}/images`.
5. Publish it: `PUT /api/v1/admin/products/{productId}` with the status `ACTIVE` and the `version` of the last response.
6. *Logout*, and find it as a customer: `GET /api/v1/products`. The `imageUrl` opens in the browser.

| To see | Where |
|---|---|
| The tables | `docker compose exec postgres psql -U postgres -d app -c 'SELECT sku, status FROM catalog_svc.product'` (in `infra`) |
| The images | RustFS console, http://localhost:9001, with `RUSTFS_ACCESS_KEY` and `RUSTFS_SECRET_KEY` of `infra/.env` |

### The published image

It has no Swagger UI. With the infrastructure running:

```bash
source infra/.env
docker run --rm --network host \
  -e DB_PASSWORD="$CATALOG_DB_PASSWORD" -e RUSTFS_ACCESS_KEY="$RUSTFS_ACCESS_KEY" -e RUSTFS_SECRET_KEY="$RUSTFS_SECRET_KEY" \
  ghcr.io/ppossatto/catalog-service:0.1.0

curl http://localhost:8081/api/v1/products
```

`--network host` needs Linux, or a Docker Desktop with that option enabled.

## Test it

```bash
(cd services/catalog-service && mvn verify)
```

The integration tests start Postgres, Valkey, Kafka, the schema registry and RustFS with Testcontainers, so they only
need Docker. They do not use the local environment.

## Configuration

| Variable | Default | For |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/app`, `catalog_svc`, empty | Postgres |
| `RUSTFS_S3_URL` | `http://localhost:9000` | RustFS |
| `RUSTFS_ACCESS_KEY`, `RUSTFS_SECRET_KEY` | none, required | RustFS |
| `STORAGE_PUBLIC_URL` | `http://localhost:9000/catalog` | Address of the images in the browser |
| `VALKEY_URL` | `redis://localhost:6379` | Cache |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Events |
| `SCHEMA_REGISTRY_URL` | `http://localhost:8087/apis/registry/v3` | Schemas of the events |
| `KEYCLOAK_ISSUER_URI`, `KEYCLOAK_JWK_SET_URI` | realm `commerce` in `http://localhost:8180` | Tokens |
| `STOCK_RESERVATION_TIME` | `15m` | How long the units of an order wait for its payment |

The ones that every service has are in [docs/services.md](../../docs/services.md#configuration-through-environment-variables).

## Decisions

| Topic | ADR |
|---|---|
| Stock and reservations | [0001](../../docs/adr/0001-stock-in-catalog-service.md) |
| Two levels of categories | [0002](../../docs/adr/0002-two-level-categories.md) |
| Images | [0003](../../docs/adr/0003-product-images-through-the-service.md) |
| Deleted and hidden products | [0011](../../docs/adr/0011-hidden-products-and-appeals.md), [0012](../../docs/adr/0012-product-sku-and-deletion.md) |
| Cache | [0019](../../docs/adr/0019-cache-in-valkey.md) |

Diagrams: [tables](../../docs/diagrams/README.md#catalog-domain),
[browse](../../docs/diagrams/README.md#catalog-browse-and-search),
[products](../../docs/diagrams/README.md#catalog-create-and-update-a-product),
[stock](../../docs/diagrams/README.md#catalog-stock-reservation-and-release).
