# 0016. Error origin in the responses

- **Status:** Accepted
- **Date:** 2026-12-23
- **Issue:** #44

## Context

When a request fails, the caller cannot tell if the error happened in the service itself or in something it called. Every failure looked like a bug of the service that answered.

## Decision

Every 5xx response is a `ProblemDetail` that says where the error comes from:

| Origin                                       | Status | `source`     |
| -------------------------------------------- | ------ | ------------ |
| Internal: a bug or a wrong configuration     | `500`  | `internal`   |
| Dependency not available                     | `503`  | `dependency` |
| Dependency did not answer in time            | `504`  | `dependency` |
| Dependency answered with an error of its own | `502`  | `dependency` |

- **One domain exception:** `DependencyException`, with the logical name of the dependency and the kind of failure. The outbound adapters throw it. Anything else is internal.
- **`traceId`** is in every error answered by the application, 4xx included. The 401 and 403 of Spring Security have no body.
- **`dependency`** is in the response only when `app.errors.expose-dependency` is `true`: the `local` profile and DEV. In PROD it would show the internal architecture. The log, the trace and the metric always have it.
- **A 5xx never contains the message of an exception.** It can have internal data.

How each error is translated:

| Error                                                              | Result                                             |
| ------------------------------------------------------------------ | -------------------------------------------------- |
| gRPC `UNAVAILABLE`, `RESOURCE_EXHAUSTED`                           | not available                                      |
| gRPC `DEADLINE_EXCEEDED`                                           | timeout                                            |
| gRPC `INTERNAL`, `UNKNOWN`, `DATA_LOSS`                            | invalid response: the bug is in the called service |
| Other gRPC errors, such as `INVALID_ARGUMENT` or `UNAUTHENTICATED` | internal: this service made a wrong call           |
| Postgres: no connection, no resources, server stopping             | not available, `database`                          |
| Postgres: wrong SQL, broken constraint                             | internal                                           |
| Keycloak: no keys to check a token                                 | not available, `keycloak`                          |
| Schema registry: no connection to read the schema of an event      | not available, `schema-registry`                   |

- **Postgres, Keycloak and the schema registry are recognized in one place,** `ErrorReporter`. Their errors appear outside the adapters: when a transaction starts, in a security filter, or while an event is read.
- **An event has no response.** Its consumer uses the same rule to decide if it waits for the dependency ([0008](0008-order-saga-and-outbox.md)).
- **A filter covers the errors of the other filters.** An exception handler only sees the errors of the controllers.
- **A request waits at most 5 seconds for a database connection.** The default is 30.
- **The errors of the business** are `NotFoundException`, `ConflictException` and `BusinessRuleException`: 404, 409 and 422 in REST, and `NOT_FOUND`, `ABORTED` and `FAILED_PRECONDITION` in gRPC.
- **A gRPC server** answers `UNAVAILABLE` or `DEADLINE_EXCEEDED` when a dependency failed, and `INTERNAL` for a bug. The next service in the chain can then apply the same table.
- **Log and metric:** dependency errors are `WARN` (the cache has its own rule, [0019](0019-cache-in-valkey.md)) and count in `dependency_errors_total{dependency, kind}`. Internal errors are `ERROR`. Grafana has a dashboard and an alert per dependency.

## Consequences

- In a chain, each service names only the one it called. If Postgres fails for catalog, order says `catalog`. The trace shows the whole path.
- Each new client needs its translation. An adapter that forgets it shows the failure as internal.
- A pool with no free connections also counts as `database` not available, even when the cause is a slow query of ours.
- Spring Security keeps the Keycloak keys in memory, so a short stop of Keycloak may not be noticed.
- Outside `local` most `traceId` have no trace in Tempo, because only 10% are sampled. Loki has all the logs.
