# Services: creating and updating

This guide covers the lifecycle of a backend service in this monorepo:
how a service is generated from `services/_template`, how to run it locally,
and how to bring later template changes into services that already exist.

- [Overview](#overview)
- [Prerequisites](#prerequisites)
- [The template](#the-template)
- [Creating a service](#creating-a-service)
- [Running a service locally](#running-a-service-locally)
- [Observability](#observability)
- [Errors](#errors)
- [REST and gRPC contracts](#rest-and-grpc-contracts)
- [Avro events](#avro-events)
- [CI and container images](#ci-and-container-images)
- [Changing the template](#changing-the-template)
- [Syncing existing services](#syncing-existing-services)
- [Troubleshooting](#troubleshooting)

---

## Overview

```
services/_template ──new-service.sh──► services/<name>     (once, at creation)
        │                                    ▲
        └──────────sync-service.sh───────────┘              (every time the template changes)
```

| Script | Purpose |
|---|---|
| `scripts/new-service.sh <name>` | Generates a new service from the template |
| `scripts/sync-service.sh <name>` | Applies template changes to an existing service (3-way merge) |
| `scripts/infra.sh start`, `stop` | Starts and stops the local infrastructure, and adds what a new service needs |
| `scripts/create-env.sh` | Creates `infra/.env` with random passwords, or adds the missing ones. Used by `infra.sh` |
| `scripts/run-local.sh <name>` | Runs a service with the `local` profile and the passwords of `infra/.env` |
| `scripts/lib/template.sh` | Shared logic (renaming rules, example files). Sourced by the other scripts, never run directly |

`new-service.sh` and `sync-service.sh` use the same renaming logic, so a synced file looks exactly as if the service
had been generated from the current template.

## Prerequisites

- Bash, Git and the usual Unix tools (`sed`, `find`, `tar`, `cmp`)
- JDK 25 and Maven 3.9+ (enforced by `build-parent`)
- Docker, for the local stack (`infra/compose.yaml`) and for Testcontainers in integration tests
- Run every script from the repository root

## The template

`services/_template` is a complete, working service. It builds, its tests pass, and it follows
the architecture every service must follow. It uses a small **Item/Catalog example** to show
each piece working end to end. Each new service replaces that example with its real domain.

### Package layout (hexagonal architecture)

```
com.ppossatto.<pkg>/
├── domain/
│   ├── model/            entities and domain exceptions (plain Java, no Spring/JPA)
│   └── port/
│       ├── in/           use case interfaces
│       └── out/          what the use cases need from outside (repositories, clients)
├── application/          use case implementations (only depend on ports)
├── adapter/
│   ├── in/               web (REST controllers), grpc (called by other services), scheduling (jobs)
│   └── out/              persistence (JPA), grpc (other services), messaging,
│                         thirdparty (external HTTP APIs)...
└── config/               Spring wiring (use case beans, security)
```

`ArchitectureTest` (ArchUnit) enforces these rules on every build:

- `domain` does not depend on `application`, `adapter`, `config`, Spring, Jakarta, Avro events or gRPC
- `application` does not depend on `adapter`, `config`, Spring, Jakarta, Avro events or gRPC
- inbound and outbound adapters do not depend on each other
- adapters reach the core only through ports, never through `application`
- HTTP clients are used only in `adapter/out/thirdparty`: other services are called through gRPC

### What every service gets from the template

| Item | Where |
|---|---|
| Virtual threads | `application.yaml` → `spring.threads.virtual.enabled` |
| Log format | `src/main/resources/logback-spring.xml` (`LOG_PATTERN`) |
| Error responses, their log and their metric | `adapter/in/web/ApiExceptionHandler`, `adapter/in/error/ErrorReporter`, `domain/model/*Exception` |
| Traces, metrics and logs | `config/ObservabilityConfig.java`, `application.yaml` → `management`, `jdbc` |
| Keycloak JWT validation, realm roles as `ROLE_*`, the `sub` as user | `config/SecurityConfig.java` + `spring.security.oauth2.resourceserver.jwt.*` |
| Access rules: `admin` in `/api/v1/admin/**`, `seller` in `/api/v1/seller/**`, login in the rest | `config/SecurityConfig.java`; public paths of the service in `config/PublicEndpoints.java` |
| Connection settings (Postgres, mail, Valkey, Kafka, RustFS) | `application.yaml`, overridable through environment variables |
| Kafka topic names | `application.yaml` → `app.kafka.topics` |
| Avro serializer and deserializer with the schema registry | `application.yaml` → `spring.kafka`, checked by `SchemaRegistryIT` |
| gRPC client with a default deadline, one channel per service called | `application.yaml` → `spring.grpc.client.channel`, `config/GrpcClientConfig.java` |
| Token of the service in its gRPC calls, and check of the calling service | `config/GrpcSecurityConfig.java`, `adapter/out/thirdparty/KeycloakServiceToken`; allowed callers in `config/GrpcAccessRules.java` |
| In-memory gRPC servers for the tests and the `local` profile | `src/test/java/.../fake/` |
| WireMock for third-party APIs in the `local` profile | `src/test/java/.../local/`, `src/test/resources/application-local.yaml`, `src/test/resources/wiremock/` |
| Unit, integration and architecture tests | `src/test/java/...` |
| Container image | `Dockerfile` |

Build plugins and dependencies shared by all services live in `build-parent/pom.xml`,
not in the template. A change there applies to every service immediately, with no sync needed.

## Creating a service

```bash
./scripts/new-service.sh order-service
```

The name must be lowercase letters, digits and hyphens. Names starting with `_` are reserved.

### What the script derives from the name

For `order-service`:

| Item | Value |
|---|---|
| Directory and Maven `artifactId` | `services/order-service` |
| Java package | `com.ppossatto.order` |
| Main class | `OrderApplication` |
| Postgres role and schema | `order_svc` |
| Password variable | `ORDER_DB_PASSWORD` |

The schema has the same name as the role. That puts it in Postgres' default `search_path`
(`"$user"`) and avoids reserved words: `CREATE SCHEMA order` would fail.

### What the script changes

| File | Change |
|---|---|
| `services/<name>/` | Copy of the template with every rename applied |
| `services/<name>/.template-ref` | Version of the template used (hash of the folder), needed by `sync-service.sh` |
| `infra/data/postgres/init/01-schemas.sh` | `CREATE ROLE` / `CREATE SCHEMA` for the service |
| `infra/.env.example` | `<PKG>_DB_PASSWORD=` |
| `.github/workflows/<name>.yml` | CI workflow (build, test, SonarQube Cloud, image on release tag) |

Running it twice for the same name fails. The Postgres and `.env.example` entries are never duplicated.

> **Commit the template before creating a service.** If `services/_template` has uncommitted
> changes, `.template-ref` is not written and a later sync needs `--from <commit>`.

### After creating it

Replace the Item/Catalog example with the real domain. The script prints this list with full
paths. Every path below is relative to `services/<name>/`, with `<pkg>` standing for the service package.

1. **Domain model:** rename `domain/model/Item.java` to your aggregate and keep it plain Java.
   Replace or delete the example exceptions.
2. **Ports:**
   - `domain/port/in`: one interface per use case.
   - `domain/port/out`: one interface per external need (persistence, other services, Kafka).
3. **Application:** implement the use cases in `application/` using only ports, then update
   the wiring in `config/UseCaseConfig.java`.
4. **Adapters:** replace the controller, the JPA classes and `CatalogGrpcAdapter` with your own.
   Update the gRPC clients in `config/GrpcClientConfig.java`.
5. **Database:** replace `V1__create_item_table.sql` with your first migration. Flyway runs it
   in the service schema automatically.
6. **Configuration:**
   - `application.yaml`: `server.port` (also `EXPOSE` in the `Dockerfile`), gRPC channels and Kafka topics.
   - `infra/observability/prometheus/prometheus.yaml`: a new target with the port of the service.
   - `application-local.yaml`: in-memory gRPC channels and WireMock URLs for the `local` profile.
   - `wiremock/mappings/`: the local stubs.
7. **Tests:** replace `ItemServiceTest`, `ItemFlowIT` and `fake/FakeCatalogServer`. Keep `ArchitectureTest` as it is.

Then format, build and commit:

```bash
(cd services/order-service && mvn spotless:apply verify)
git add -A && git commit -m "Add order-service"
```

## Running a service locally

### Infrastructure

```bash
./scripts/infra.sh start
./scripts/infra.sh stop     # the data is kept
```

| Component | Host address | UI |
|---|---|---|
| Postgres | `localhost:5432` | – |
| Valkey | `localhost:6379` | – |
| Kafka | `localhost:9092` (containers: `kafka:29092`) | Kafka UI: http://localhost:8085 |
| Apicurio (schema registry) | `localhost:8087` (containers: `apicurio:8080`) | schemas in Kafka UI |
| RustFS (S3) | `localhost:9000`, buckets `catalog` and `seller-documents` (created by `rustfs-init`) | http://localhost:9001 |
| Mailpit (SMTP) | `localhost:1025` | http://localhost:8025 |
| Keycloak | `localhost:8180` | http://localhost:8180 |

`start` creates `infra/.env` the first time. After adding a service, run it again: it adds the password of the
service to `infra/.env`, and its role and schema to Postgres. It never changes what already exists.

#### Keycloak realm

`infra/security/keycloak/commerce-realm.json` is imported when Keycloak starts. It is only for local use:

| User | Password | Roles |
|---|---|---|
| `admin@example.com` | `admin` | `admin` |
| `customer@example.com` | `customer` | `customer` |
| `seller@example.com` | `seller` | `seller`, `customer` |

- Their ids are fixed, so the `sub` stays the same when the realm is created again.
- "Forgot password" sends an email to Mailpit.
- Keycloak ignores the file when the realm already exists. After changing it, delete the realm in the admin console
  (*Realm settings* → *Action* → *Delete*) and run `docker compose restart keycloak`. The accounts created by hand are lost.

### The service

```bash
./scripts/run-local.sh order-service
```

It takes `DB_PASSWORD`, `CLIENT_SECRET` and the RustFS keys from `infra/.env`. To set another variable, write it
before the command: `SERVER_PORT=9999 ./scripts/run-local.sh order-service`.

The `local` profile calls nothing outside the service. Other services are in-memory gRPC servers,
the classes in `src/test/java/.../fake/`. Third-party HTTP APIs are answered by an embedded WireMock
server on port `8089`. Its stubs live in `src/test/resources/wiremock/`:

- `mappings/`: request/response definitions (JSON)
- `__files/`: response bodies referenced by `bodyFileName`

All of this lives in `src/test`, so WireMock never ends up in the production jar.

### Ports

| Service | HTTP | gRPC (HTTP + 1000) |
|---|---|---|
| `catalog-service` | 8081 | 9081 |
| `order-service` | 8082 | 9082 |
| `payment-service` | 8083 | 9083 |
| `notifications-service` | 8084 | 9084 |
| `customer-service` | 8086 | 9086 |

`8085`, `8087`, `8089` and `8090` are used by the local tools.
Another port for a single run: `SERVER_PORT=9999`.

### Configuration through environment variables

Every connection setting has a local default and can be overridden:

| Variable | Default |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/app`, `<pkg>_svc`, empty |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8180/realms/commerce` |
| `KEYCLOAK_JWK_SET_URI` | `<issuer>/protocol/openid-connect/certs` |
| `KEYCLOAK_TOKEN_URI` | `<issuer>/protocol/openid-connect/token` |
| `CLIENT_SECRET` | empty. Secret of the service in Keycloak, only if it calls other services |
| `MAIL_HOST`, `MAIL_PORT` | `localhost`, `1025` |
| `VALKEY_URL` | `redis://localhost:6379` |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` |
| `SCHEMA_REGISTRY_URL` | `http://localhost:8087/apis/registry/v3` |
| `CATALOG_GRPC_TARGET` | `static://localhost:9081` (gRPC port = HTTP port + 1000) |
| `RUSTFS_S3_URL` | `http://localhost:9000` |
| `RUSTFS_ACCESS_KEY`, `RUSTFS_SECRET_KEY` | none: catalog-service and customer-service do not start without them. The ones of `infra/.env` |
| `RUSTFS_PUBLIC_URL` | `http://localhost:9000`. Address of RustFS in the browser: the links to the documents of the sellers are signed for it (customer-service) |
| `STOCK_RESERVATION_TIME` | `15m`. How long the units of an order wait for its payment (catalog-service) |
| `STORAGE_PUBLIC_URL` | `http://localhost:9000/catalog`. Where the browser reads the product images (catalog-service) |
| `APP_ERRORS_EXPOSE_DEPENDENCY` | `false`. `true` in the `local` profile and in DEV, never in PROD |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | not set: traces and logs are not exported |
| `TRACING_SAMPLING_PROBABILITY` | `0.1` (10% of the requests). Always 100% in the `local` profile |

When a service runs in a container, set `KEYCLOAK_JWK_SET_URI` and `KEYCLOAK_TOKEN_URI` to the internal address
(`http://keycloak:8080/realms/<realm>/protocol/openid-connect/certs` and `.../token`) and keep
`KEYCLOAK_ISSUER_URI` on the public one. The issuer must match the `iss` claim of the tokens.

## Observability

The reasons are in [ADR 0015](adr/0015-observability.md). Start the tools, then the service:

```bash
./scripts/infra.sh start --observability
OTEL_EXPORTER_OTLP_ENDPOINT=http://localhost:4318 ./scripts/run-local.sh catalog-service
```

| To see | Where |
|---|---|
| Traces | Grafana (http://localhost:3000) → Explore → Tempo |
| Logs | Grafana → Explore → Loki, for example `{service_name="catalog-service"}` |
| Metrics | Grafana → Explore → Prometheus, for example `jvm_memory_used_bytes{service="catalog-service"}` |
| Errors | Grafana → Dashboards → Platform → Errors |
| Alerts | Grafana → Alerting. Messages: http://localhost:8090/alerts |

A trace opens its logs, and a log line opens its trace.

- Every service in `prometheus.yaml` that is not running appears as down, also on your machine.
- Alert thresholds and durations: `infra/observability/grafana/provisioning/alerting/rules.yaml`.
- To write the `traceId` in code, inject `io.micrometer.tracing.Tracer`.

## Errors

The rules are in [ADR 0016](adr/0016-error-origin.md). A 5xx says where the error comes from:

| Origin | Status | `source` |
|---|---|---|
| A bug or a wrong configuration of this service | `500` | `internal` |
| Dependency not available | `503` | `dependency` |
| Dependency did not answer in time | `504` | `dependency` |
| Dependency answered with an error of its own | `502` | `dependency` |

To find a failed request, take the `traceId` of the response and search in Grafana → Explore → Loki:
`{service_name="catalog-service"} | trace_id="<traceId>"`. Tempo only has the sampled requests, 10% outside `local`.

**A new outbound adapter** catches the exceptions of its client and throws `DependencyException`:

- gRPC: `throw GrpcErrors.translate("<service>", e)`, in `adapter/out/grpc`.
- Third-party HTTP API: no connection, `429` or `503` → `UNAVAILABLE`; timeout → `TIMEOUT`; any other 5xx → `INVALID_RESPONSE`.
  A 4xx is a bug of this service: throw `IllegalStateException`. Example: `StripePaymentGatewayAdapter` in payment-service.
- Postgres: nothing to do, `ErrorReporter` recognizes it.

The dependency name is a fixed word in lowercase (`catalog`, `stripe`, `storage`), never data of the request.

**Business errors** are domain exceptions. The use case throws them, and `ApiExceptionHandler` turns them into the response:

| Exception | Status |
|---|---|
| `NotFoundException` | `404` |
| `ConflictException` | `409` |
| `BusinessRuleException` | `422` |

The caller reads their message, so it never has internal data. A controller needs no `@ExceptionHandler`.

## Cache

The rules are in [ADR 0019](adr/0019-cache-in-valkey.md). `catalog-service` is the example.

1. Add `spring-boot-starter-cache` and `spring-boot-starter-data-redis` to the `pom.xml` of the service.
2. Copy `config/CacheConfig.java` and `config/CacheFailures.java`, the timeouts and `management.health.redis` of
   `application.yaml`, and the `valkey` container of `TestcontainersConfiguration`.
3. Declare each cache in `CacheConfig`, with its type and its time to live.
4. Write the adapter in `adapter/out/cache`, with `@Cacheable` and `@CacheEvict`. The use case calls the second one after the commit.

To see what is in the cache: `docker compose exec valkey valkey-cli keys 'catalog:*'`, from `infra`.

## REST and gRPC contracts

The rules are in [ADR 0014](adr/0014-contract-testing.md).

| API | Contract | Used by |
|---|---|---|
| REST | `contracts/openapi/<service>-v<major>.yaml` | the frontend |
| gRPC | `contracts/proto/ppossatto/<service>/v<major>/*.proto` | other services |

Check the contracts before opening a pull request (needs Docker):

```bash
git fetch origin
./scripts/check-contracts.sh
```

A new optional field stays in the same version. Any breaking change needs a `v2` next to `v1`.

### Adding a REST API

The conventions are in [ADR 0017](adr/0017-rest-api-conventions.md). `catalog-service` is the example.

1. Write `contracts/openapi/<service>-v1.yaml`. Each tag becomes one Java interface.
2. In the `pom.xml` of the service, add `springdoc-openapi-starter-webmvc-ui` and the `openapi-generator-maven-plugin`
   with `inputSpec`, `apiPackage` and `modelPackage`. The version and the options come from `build-parent`.
3. Copy the `testResources` block too: it gives the contract to Swagger UI and keeps it out of the jar.
4. Turn springdoc off in `application.yaml` and on in `application-local.yaml`, with `swagger-ui.url` pointing to the contract.
5. Write a controller for each generated interface (`...api.<Tag>Api`) and map its models to the domain.
6. Add the operations with `security: []` to `config/PublicEndpoints.java`.
7. In `commerce-realm.json`, add the port of the service to `redirectUris` and `webOrigins` of the client `swagger-ui`.

The code is generated by `mvn compile` in `target/generated-sources/openapi` and is never committed.

**Swagger UI:** run the service with the `local` profile and open http://localhost:8081/swagger-ui.html (catalog-service) or http://localhost:8086/swagger-ui.html (customer-service).
It shows the contract, so it also lists operations without a controller yet: those answer an error.
*Authorize* opens the login of Keycloak. The token lasts 5 minutes: after a `401`, log in again.

### Calling another service

1. Import its stub in `config/GrpcClientConfig.java` and add its channel in `application.yaml`
   (`spring.grpc.client.channel.<service>`), always with a deadline.
2. Write the adapter in `adapter/out/grpc`. It implements a port and maps the messages to the domain.
3. Add a fake server in `src/test/java/.../fake/` and its `in-process:<service>` channel in
   `application-local.yaml`. Use `ItemFlowIT` and `FakeCatalogServer` of the template as the example.
4. The first time a service calls another one, it needs a client in Keycloak ([ADR 0018](adr/0018-grpc-authentication.md)):
   - copy the client `order-service` in `commerce-realm.json`, with the name of the service and `${<PKG>_CLIENT_SECRET}`;
   - add that variable to the `keycloak` service in `infra/compose.yaml` and to `infra/.env.example`;
   - run the service with the same value in `CLIENT_SECRET`.

The token is added to every call. The adapter does nothing for it.

### Exposing a gRPC API

`catalog-service` is the example.

1. Write `contracts/proto/ppossatto/<service>/v1/<name>.proto`. Say in it which statuses each method answers.
2. Add `spring-boot-starter-grpc-server` to the `pom.xml` of the service and set `spring.grpc.server.port` (HTTP port + 1000).
   Add the port to `EXPOSE` in the `Dockerfile`.
3. In `src/test/resources`, set the port to `0` in `config/application.yaml` and to the real one in `application-local.yaml`.
   Otherwise the tests clash with the service running on your machine.
4. Write the service in `adapter/in/grpc`, as a `@Component` that extends `...ImplBase`.
5. List the services that may call each method in `config/GrpcAccessRules.java`. Any other call is rejected.
6. When the user matters, add a `sub` field to the request. The called service never receives the token of the user.

| Error | Status |
|---|---|
| The request is wrong: a value is missing, out of range or repeated | `INVALID_ARGUMENT`, thrown by the adapter |
| `NotFoundException` | `NOT_FOUND` |
| `ConflictException` | `ABORTED` |
| `BusinessRuleException` | `FAILED_PRECONDITION` |

An answer that the caller has to handle, such as "not enough stock", is data in the response, not an error.

## Avro events

The rules are in [ADR 0013](adr/0013-schema-registry-and-avro.md). To add or change an event:

1. Create or edit `contracts/avro/<service>/<topic>.avsc`, for example
   `contracts/avro/order/order.order-created.v1.avsc`, with the namespace `com.ppossatto.events.order.v1`.
   Define nested types inside the same file. A new field needs a default.
2. Check it against the local registry:
   ```bash
   ./scripts/avro-registry.py register --url http://localhost:8087
   ```
3. Build the service. `mvn generate-sources` creates the classes in `target/generated-sources/avro`.
   Use them only in `adapter/in/messaging` and `adapter/out/messaging`.

**To consume an event,** write a `@KafkaListener` in `adapter/in/messaging`, with its topic in `app.kafka.topics`.
It only calls a use case: `config/KafkaErrorConfig.java` handles the errors. `catalog-service` is the example.

- Throw nothing for an event that has no effect, for example a repeated one.
- A dependency is down: the event is tried again until it works.
- Any other error: three tries, and then `<topic>.dlt`, with an alert in ntfy. The message there has the same content, and
  its headers say what failed. After fixing the cause, send it to its topic again.
- The tests do not start the listeners. One that needs them sets `spring.kafka.listener.auto-startup=true`.

In a pull request, the `contracts-avro` workflow rejects incompatible schemas. In the `local`
profile a service registers its schemas by itself. In any other environment they must be
registered first, with the same script.

## CI and container images

Each service has its own workflow, `.github/workflows/<name>.yml`, generated by
`write_workflow` in `scripts/lib/template.sh`. Pull requests and pushes to `main` run only when
files change in `services/<name>/`, `build-parent/` or `contracts/`.

| Event | Build + tests | SonarQube Cloud | Image |
|---|---|---|---|
| Pull request | yes | yes (if `SONAR_TOKEN` is available) | no |
| Push to `main` | yes | yes | no |
| Tag `<name>/v<semver>` | yes | no: `main` already analyzed the commit | `ghcr.io/<owner>/<name>:<semver>` and `:latest` |
| Manual run (*Run workflow*) | yes | yes | `ghcr.io/<owner>/<name>:sha-<short-sha>` |

The workflow is trunk-based: `main` is always releasable, and a release is a tag.
Tags are prefixed with the service name, so each service is versioned independently in the monorepo.

### Releasing a service

```bash
git checkout main && git pull
git tag -a order-service/v1.2.0 -m "order-service v1.2.0"
git push origin order-service/v1.2.0
```

Before the tag:

- `main` is green, with the Sonar quality gate.
- No operation of the release is a draft in the contract: remove `x-stability-level: draft` ([ADR 0017](adr/0017-rest-api-conventions.md)).
- A manual run of the workflow publishes the image as `sha-<short-sha>`. Run it locally once.

The version is only in the tag, never in the `pom.xml`. Use [semantic versioning](https://semver.org/). Tag pushes always run the workflow, even
though the `paths` filter does not match: GitHub does not evaluate path filters for tag pushes.

Publishing uses the built-in `GITHUB_TOKEN`, so no secret is needed. Images are private
the first time they are published. Make them public in the package settings on GitHub if others
should be able to pull them.

### SonarQube Cloud

The analysis runs in the same Maven call as the build (`mvn verify ...sonar-maven-plugin:sonar`),
so it reuses the compiled classes and the JaCoCo reports (unit and integration coverage).
`-Dsonar.qualitygate.wait=true` makes the job fail when the quality gate fails.

Settings live in `build-parent/pom.xml`:

| Property | Value |
|---|---|
| `sonar.host.url` | `https://sonarcloud.io` |
| `sonar.organization` | `ppossatto-1`, the key of the SonarQube Cloud organization (not its name) |
| `sonar.projectKey` | `ppossatto_${project.artifactId}` (e.g. `ppossatto_order-service`) |
| `sonar.coverage.jacoco.xmlReportPaths` | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-it/jacoco.xml` |

One-time setup:

1. In SonarQube Cloud, select *Analyze new project*, then *Setup a monorepo*, and create one project
   **per service** with the key above.
2. Turn off *Automatic Analysis* for those projects: the analysis comes from CI.
3. Create a token and add it to the GitHub repository as the secret `SONAR_TOKEN`.

Without `SONAR_TOKEN` (for example, pull requests from forks) the workflow skips the analysis
and still builds and tests.

### Updating the workflow of existing services

The workflow lives outside `services/`, so `sync-service.sh` does not merge it. To regenerate it
from the current generator:

```bash
./scripts/sync-service.sh order-service --workflow
git diff -- .github/workflows/
```

This overwrites the file: re-apply any manual change you made to it.

## Changing the template

1. Change `services/_template`. It must keep building and passing its tests on its own:
   ```bash
   (cd services/_template && mvn spotless:apply verify)
   ```
2. Do not use the words `template`, `template-service`, `template_svc` or `TemplateApplication`
   for anything that should stay literal: the renaming replaces them in `.java`, `.xml`, `.yaml`
   and `.sql` files.
3. If you add a new **example** file that services are expected to replace, add its exact file
   name to `EXAMPLE_FILES_REGEX` in `scripts/lib/template.sh`. Otherwise it will be synced into
   every service. The list uses exact names, not prefixes, so a service's own files are not
   excluded by accident (e.g. `CatalogApplication.java` in `catalog-service`).
4. Commit the change.
5. Sync the existing services (next section).

## Syncing existing services

```bash
./scripts/sync-service.sh order-service --dry-run   # show what would change
./scripts/sync-service.sh order-service             # apply
./scripts/sync-service.sh --all                     # every service that has a .template-ref
./scripts/sync-service.sh order-service --workflow  # also regenerate the CI workflow
```

### How it works

The script runs a 3-way merge for every file, the same idea as `git merge`:

| Side | Content |
|---|---|
| base | the template version in `services/<name>/.template-ref`, renamed for the service |
| theirs | the template at its latest commit, renamed for the service |
| ours | the service as it is now |

Only what changed in the template between *base* and *theirs* is applied. The service's own code
is kept. When the template and the service changed the same lines, the file gets conflict markers.
When it finishes, `.template-ref` points to the new template version.

`.template-ref` stores the hash of the template folder (`git rev-parse <commit>:services/_template`), not a
commit. Pull requests are merged with rebase, which replaces the commits but keeps the content.

### What happens to each file

| Situation | Result | Reported as |
|---|---|---|
| Template did not change the file | untouched | – |
| Template changed it, the service did not touch those lines | merged | `updated` |
| Both changed the same lines | conflict markers in the file | `CONFLICT` |
| New in the template | copied into the service | `added` |
| New in the template, but the service already has a different file at that path | conflict markers | `CONFLICT` |
| Deleted from the service on purpose | left deleted | `skipped` |
| Removed from the template | kept in the service; delete it yourself if no longer needed | `removed from template, kept here` |
| Item/Catalog example file | never synced | – |

### Requirements

- The template changes are committed.
- The service has no uncommitted changes. Commit or stash first, so the result can be reviewed and undone.

### After syncing

```bash
git diff -- services/                    # review
# resolve any <<<<<<< / >>>>>>> markers in the CONFLICT files
(cd services/order-service && mvn spotless:apply verify)
git add -A && git commit -m "Sync order-service with template"
```

To discard the sync:

```bash
git restore -- services/order-service && git clean -fd -- services/order-service
```

### Exit codes

| Code | Meaning |
|---|---|
| `0` | Success (or already up to date) |
| `1` | Error: unknown service, uncommitted changes, unknown commit, not a git repository |
| `2` | Synced, but there are conflicts to resolve |

### Services without `.template-ref`

Services generated before `.template-ref` existed, or while the template had uncommitted
changes, do not have the file. Pass the template commit the service was created from:

```bash
git log --oneline -- services/_template        # find the commit
./scripts/sync-service.sh order-service --from <commit>
```

After the first sync, `.template-ref` is written and `--from` is no longer needed.

## Troubleshooting

| Problem | Cause and fix |
|---|---|
| `services/_template has uncommitted changes` | Commit the template first. Both scripts read it from Git history. |
| `[<name>] has uncommitted changes` | Commit or stash the service's changes, then sync again. |
| `[<name>] no .template-ref` | Use `--from <commit>` (see above). |
| `[<name>] unknown template version` | Run `git fetch`. If it still fails, that version never reached `main`: use `--from <commit>` with the template commit the service was last synced with. |
| Many conflicts in one sync | The service diverged a lot in that file. Resolve them once: the next sync starts from the new base. |
| A synced file brought back example code | That file is missing from `EXAMPLE_FILES_REGEX`. Add it, discard the sync and run it again. |
| `Migration checksum mismatch` or `applied migration not resolved locally` | The local database ran another version of a migration. Create only the schema of that service again: `DROP SCHEMA <pkg>_svc CASCADE; CREATE SCHEMA <pkg>_svc AUTHORIZATION <pkg>_svc;`. Its local data is lost. |
| New service has no database schema | `01-schemas.sh` runs only on an empty volume. Run `./scripts/infra.sh start`. |
| `Could not resolve artifact reference by content` when publishing | The schema is not registered. Run `./scripts/avro-registry.py register --url <registry>`. |
| `REJECTED ... HTTP 409` | The schema cannot read events of an earlier version. Add a default to the new field or create a `v2` topic. Locally, a rejected experiment can also be a version you registered before: use another topic name or delete the subject. |
| Apicurio does not start: `password authentication failed for user "registry_svc"` | The volume is older than the role. Run `./scripts/infra.sh start`. |
| `contracts-api` fails | The change breaks the consumers of the contract. Create a `v2` or keep the old field. |
| `UNAVAILABLE` or `DEADLINE_EXCEEDED` when calling another service | Check the channel target (`<SERVICE>_GRPC_TARGET`) and that the service is running. |
| `Keycloak rejected the client of this service` | `CLIENT_SECRET` is empty or different from the one in Keycloak, or the service has no client in the realm. |
| `PERMISSION_DENIED` when calling another service | The method has no rule for the calling service. Add it to `GrpcAccessRules` of the called one. |
| `required variable ..._CLIENT_SECRET is missing a value` | Run `./scripts/infra.sh start`: it adds the variables that are missing in `infra/.env`. |
| `401` with a valid token | The `iss` claim does not match `KEYCLOAK_ISSUER_URI`. Check `KC_HOSTNAME` in `infra/compose.yaml` and the realm name in the URL. |
| A target is `down` in http://localhost:9090/targets but the service is running | On Linux, the firewall can block the containers from reaching the host. Allow the Docker networks: `sudo ufw allow from 172.16.0.0/12 to any port 8081:8086 proto tcp`. |
| No traces or logs in Grafana | Start the service with `OTEL_EXPORTER_OTLP_ENDPOINT=http://localhost:4318`. |
| `Failed to export` in the logs of a service | The endpoint is set but the collector is not running. The service keeps working. |
| `mvn verify` fails on formatting | Run `mvn spotless:apply`. |
| The first run of a new service on `main` fails in the quality gate, and Sonar shows *Not computed* | Sonar has nothing to compare with yet. Set *Administration → New Code* in the project (30 days), and run the job again. |
| Keycloak or RustFS rejects the passwords of a new `infra/.env` | The terminal has older ones exported, and Compose prefers them. Start it with `./scripts/infra.sh start`, which ignores them. |
| Sonar step fails with "project not found" | The project key in SonarQube Cloud must be `ppossatto_<artifactId>`. Check `sonar.organization` in `build-parent/pom.xml`. |
| Sonar fails saying Automatic Analysis is enabled | Turn off Automatic Analysis for that project in SonarQube Cloud. |
| Tag pushed but no image | The tag must be exactly `<name>/v<version>`, e.g. `order-service/v1.2.0`. |
