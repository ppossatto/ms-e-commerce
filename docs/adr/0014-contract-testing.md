# 0014. Contract testing

- **Status:** Accepted
- **Date:** 2026-12-23
- **Issue:** #11

## Context

A change in one service must not break the ones that use it. REST is used only by the Angular frontend, whose client is generated from OpenAPI. Services call each other only through gRPC. Events go through Kafka.

The first plan was Spring Cloud Contract for REST. It was dropped for two reasons:

- The Spring team stopped maintaining it in July 2026. It continues as a new project outside Spring, Stubborn.sh.
- Its stubs are for a Java service that calls another one over REST, and here no service does.

## Decision

- **Synchronous calls between services are gRPC, with no exception.** HTTP clients are only for third-party APIs, in `adapter/out/thirdparty`. `ArchitectureTest` rejects them anywhere else.

| Communication | Contract | Check |
|---|---|---|
| REST | `contracts/openapi/<service>-v<major>.yaml` | `oasdiff` in the `contracts-api` workflow |
| gRPC | `contracts/proto/ppossatto/<service>/v<major>/*.proto` | `buf lint` and `buf breaking` in the `contracts-api` workflow, plus an integration test |
| Kafka | `contracts/avro/<service>/<topic>.avsc` | Apicurio, see [0013](0013-schema-registry-and-avro.md) |

- **How the check works:** `scripts/check-contracts.sh` compares the contracts of the branch with the ones in `main`. A breaking change or a deleted contract fails the pull request. It also runs locally.
- **Versions:** a breaking change needs a new version next to the current one (`v2`), and `v1` stays until nobody uses it. A compatible addition, such as a new optional field, stays in the same version. A REST operation marked as `draft` can still change, see [0017](0017-rest-api-conventions.md).
- **`buf breaking` uses the `FILE` category,** the strictest one. Renaming a field is breaking, even though the binary format allows it, because it changes the generated Java code.
- **Generated code:** REST interfaces, gRPC stubs and the Angular client are generated from the contracts in every build and never committed. The Java package of the gRPC classes is `com.ppossatto.grpc.<service>.v<major>`. They stay in the adapters and in `config`.
- **Errors:** the adapter translates the gRPC status into a domain exception. The rules are in [0016](0016-error-origin.md).
- **Integration test of a gRPC client:** the called service is replaced by an in-memory gRPC server, without network. The test sends JSON to the REST endpoint and checks the Protobuf message that reaches the fake server. The pattern is in `services/_template`: `ItemFlowIT` and `fake/FakeCatalogServer`.
- **Local profile:** it uses the same fake servers, so a service runs alone.
- **Ports:** the gRPC port of a service is its HTTP port plus 1000, for example 9081 for catalog-service.

## Consequences

- No contract library and no stubs repository to maintain.
- The check compares contracts, not behaviour. That a service answers what its contract says is covered by the generated interfaces and the integration tests.
- A fake server can behave differently from the real service. Keep it as simple as the test needs.
- Removing an old version is a breaking change for the check. Do it in its own pull request, once nobody uses it, with a temporary exception agreed in the review.
- `contracts/proto/ppossatto/example` is only for the template example. No service implements it.
