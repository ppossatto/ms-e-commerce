# ms-e-commerce

An online store made of microservices, in a single repository: Java 25, Spring Boot 4, Kafka, gRPC and PostgreSQL.

The store sells its own products and, later, the ones of other sellers. The first service, the catalog, is released.
The others are in development.

## Services

| Service | What it does | Release | Quality | Coverage |
|---|---|---|---|---|
| [catalog-service](services/catalog-service/README.md) | Products, categories, stock and images | [![Release][catalog-release]][catalog-releases] | [![Quality gate][catalog-gate]][catalog-sonar] | [![Coverage][catalog-coverage]][catalog-sonar] |
| order-service | Cart and orders | in development | [![Quality gate][order-gate]][order-sonar] | [![Coverage][order-coverage]][order-sonar] |
| payment-service | Payments with Stripe | in development | [![Quality gate][payment-gate]][payment-sonar] | [![Coverage][payment-coverage]][payment-sonar] |
| notifications-service | Emails and notifications | in development | [![Quality gate][notifications-gate]][notifications-sonar] | [![Coverage][notifications-coverage]][notifications-sonar] |
| customer-service | Addresses and sellers | in development | [![Quality gate][customer-gate]][customer-sonar] | [![Coverage][customer-coverage]][customer-sonar] |

Each service has its own version. The images are in the GitHub Container Registry, for example
`ghcr.io/ppossatto/catalog-service:0.1.0`.

## Quick start

You need JDK 25, Maven 3.9 or later, and Docker.

```bash
git clone https://github.com/ppossatto/ms-e-commerce.git
cd ms-e-commerce
./scripts/create-env.sh                      # random passwords in infra/.env
(cd infra && docker compose up -d)           # Postgres, Kafka, Keycloak, Valkey, RustFS...
./scripts/run-local.sh catalog-service
```

Open http://localhost:8081/swagger-ui.html and follow the steps of the
[catalog README](services/catalog-service/README.md#run-it) to create a product and find it in the store.

## Architecture

![System context](docs/diagrams/system-context.drawio.svg)

The diagram shows the complete system, with the parts that do not exist yet.

- **Hexagonal architecture** in every service, checked by tests. All of them start from the same
  [template](docs/services.md#the-template).
- **Contract first:** the REST API is generated from OpenAPI, gRPC from Protobuf, and the events from Avro. A breaking
  change fails the pull request ([ADR 0014](docs/adr/0014-contract-testing.md)).
- **Between services:** gRPC when the answer is needed now, and Kafka for what already happened
  ([ADR 0008](docs/adr/0008-order-saga-and-outbox.md), [ADR 0009](docs/adr/0009-kafka-topic-naming.md)).
- **Data:** one PostgreSQL with a schema per service. A service never reads the schema of another one.
- **Security:** Keycloak for the users, and also for the calls between services
  ([ADR 0005](docs/adr/0005-access-rules.md), [ADR 0018](docs/adr/0018-grpc-authentication.md)).

## Tech stack

| Area | Technology |
|---|---|
| Services | Java 25, Spring Boot 4.2, Maven |
| Communication | REST (OpenAPI), gRPC (Protobuf), Apache Kafka with Avro and Apicurio Registry |
| Data | PostgreSQL 18, Valkey (cache), RustFS (images) |
| Identity | Keycloak |
| Observability | OpenTelemetry, Prometheus, Loki, Tempo, Grafana, ntfy |
| Tests | JUnit, Testcontainers, ArchUnit, oasdiff, buf |
| CI | GitHub Actions, SonarQube Cloud, GitHub Container Registry |
| Planned | Angular (web store), Coolify and SafeLine (DEV and PROD), Postal (emails) |

## Documentation

- [Services](docs/services.md): create, run, test and release a service
- [Architecture decisions](docs/adr/README.md)
- [Diagrams](docs/diagrams/README.md): system context, catalog domain and main flows
- [Use cases](docs/use-cases.md)
- [Wireframes](docs/wireframes/README.md)

## License

[MIT](LICENSE)

[catalog-release]: https://img.shields.io/github/v/tag/ppossatto/ms-e-commerce?filter=catalog-service%2Fv*&label=release
[catalog-releases]: https://github.com/ppossatto/ms-e-commerce/releases
[catalog-sonar]: https://sonarcloud.io/project/overview?id=ppossatto_catalog-service
[catalog-gate]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_catalog-service&metric=alert_status
[catalog-coverage]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_catalog-service&metric=coverage
[order-sonar]: https://sonarcloud.io/project/overview?id=ppossatto_order-service
[order-gate]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_order-service&metric=alert_status
[order-coverage]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_order-service&metric=coverage
[payment-sonar]: https://sonarcloud.io/project/overview?id=ppossatto_payment-service
[payment-gate]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_payment-service&metric=alert_status
[payment-coverage]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_payment-service&metric=coverage
[customer-sonar]: https://sonarcloud.io/project/overview?id=ppossatto_customer-service
[customer-gate]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_customer-service&metric=alert_status
[customer-coverage]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_customer-service&metric=coverage
[notifications-sonar]: https://sonarcloud.io/project/overview?id=ppossatto_notifications-service
[notifications-gate]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_notifications-service&metric=alert_status
[notifications-coverage]: https://sonarcloud.io/api/project_badges/measure?project=ppossatto_notifications-service&metric=coverage
