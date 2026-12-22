# 0013. Schema registry and Avro events

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #10

## Context

Services and ClickHouse read the same Kafka topics. They need one source for the event schemas and a payload format that every tool understands.

## Decision

- **Registry:** Apicurio Registry. Its tables live in Postgres, in the `registry_svc` schema with its own role.
- **Payload:** Confluent wire format: byte `0x00`, 4-byte schema id, Avro binary. Nothing in the headers. The id is the Apicurio `contentId`, resolved at `/apis/ccompat/v7/schemas/ids/{id}`.
- **Contracts:** one self-contained file per topic, `contracts/avro/<service>/<topic>.avsc`. Classes are generated into `target/`, never committed.
- **Namespace:** `com.ppossatto.events.<service>.v<major>`. Every service generates all the contracts together, so a type name can exist only once per namespace.
- **Subject:** `<topic>-value` (`TopicNameStrategy`).
- **Compatibility:** global rule `BACKWARD_TRANSITIVE`. A new version must read the events of every previous version, because old events stay in the topics.
- **Registration:** `scripts/avro-registry.py` registers the contracts. Services do it by themselves only in the `local` profile.
- **Pull requests:** the `contracts-avro` workflow registers the history of `contracts/avro` and then the new version in a temporary registry. An incompatible schema fails the check.
- **Hexagonal:** generated classes and Avro stay in the adapters. `ArchitectureTest` rejects them in `domain` and `application`.

## Consequences

- A new field needs a default. Renaming a field or making an incompatible type change needs a `v2` topic.
- Deploy consumers before producers when a schema changes.
- A schema must be registered before the service that publishes it is deployed. If it is not, publishing fails.
- The serializer finds its schema by content, and `avro-maven-plugin` changes that content (`avro.java.string`). The script applies the same change. `SchemaRegistryIT` and the workflow check that both stay equal, so change `stringType` and the script together.
- Avro loads classes only from trusted packages. `config/AvroConfig` trusts `com.ppossatto.events`, so events must use that namespace.
- Comments are not allowed in `.avsc` files. Use `doc`.
- The Apicurio version is the same in `infra/compose.yaml`, `build-parent/pom.xml`, `MessagingTestcontainersConfiguration` and the workflow. Update them together.
