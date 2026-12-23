# 0017. REST API conventions

- **Status:** Accepted
- **Date:** 2026-12-23
- **Issue:** #3

## Context

The REST APIs are written first as OpenAPI contracts (ADR 0014), and the frontend uses several of them. They should all look the same.

## Decision

- **Contract:** `contracts/openapi/<service>-v<major>.yaml`, in OpenAPI 3.0.3. Paths start with `/api/v<major>`. Public paths are at the root, the others under `/admin`, `/seller` or the resource of the user (ADR 0005).
- **Tags:** each tag becomes one Java interface, implemented by one controller.
- **Draft operations:** a new operation has `x-stability-level: draft`, and `check-contracts.sh` accepts breaking changes in it. The mark is removed in the first release of the service that includes the operation. From then on, a breaking change needs a new version.
- **Amounts:** `{ "amount": 9990, "currency": "EUR" }`, with the amount in cents (ADR 0004).
- **Pages:** `page` from 0 and `size`, 20 by default and 100 at most. The response has `items`, `page`, `size`, `totalItems` and `totalPages`.
- **Enums** in upper case.
- **Optional values** that do not exist are left out of the response, never sent as `null`.
- **Concurrent changes:** the response of an editable resource has `version`. The client sends it back in the `PUT`, and an old one answers 409.
- **Errors:** `ProblemDetail` with `traceId` (ADR 0016).

| Status | When |
|---|---|
| 400 | The request cannot be read, or a value is missing or out of range |
| 401, 403 | Answered by Spring Security, without body |
| 404 | It does not exist, or the caller may not see it |
| 409 | It conflicts with the current state: old version, repeated SKU |
| 422 | The request is valid, but a business rule rejects it |

- **Generated code:** interfaces and records from `openapi-generator`, in every build. The records are used only by the web adapter.
- **Swagger UI** shows the contract file itself, not what springdoc finds in the controllers. It exists only in the `local` profile.

## Consequences

- The frontend can share the code for pages, amounts and errors.
- Swagger UI shows an operation before its controller exists.
- Nothing checks yet that a controller answers what the contract says beyond the types of the generated interface. The integration tests must cover it.
- The login address in the contract is the one of the local Keycloak. Only Swagger UI uses it.
