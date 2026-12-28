# 0018. Authentication of the gRPC calls between services

- **Status:** Accepted
- **Date:** 2026-12-28
- **Issue:** #42

## Context

Services call each other only through gRPC ([0014](0014-contract-testing.md)). The called service must know who is calling. Sometimes a user is waiting ("Place order"), and sometimes there is no user at all: a Kafka event or a Stripe webhook.

## Decision

- **A service always calls with its own token,** never with the one of the user. It is a Keycloak client with the name of the service (`client_credentials`).
- **The called service checks who calls,** with the `azp` claim of the token: the Keycloak client that asked for it. Each service lists the allowed callers of each method in `GrpcAccessRules`. A method that is not in the list is closed.
- **When the user matters, the request has a field with the `sub`.** The calling service takes it from the token of the user, never from the body of the request. The called service trusts it, because it knows and allows the caller.
- **Only the services that call others have a client:** `order-service`, `payment-service` and `notifications-service`. Their secrets come from environment variables and are not in the realm file.
- **The token is kept in memory** and renewed one minute before it expires. Getting it takes at most 2 seconds: the deadline of the gRPC call does not cover that step.
- **In-memory servers receive no token.** They are only the fakes of the tests and of the `local` profile.
- **Reflection stays off** (the default). The gRPC health service has no rule, so it is closed: the health checks use the actuator, over HTTP.

| Situation | Answer |
|---|---|
| No token, or a wrong or expired one | `UNAUTHENTICATED` |
| Another service, or the token of a user | `PERMISSION_DENIED` |
| The called service cannot get the keys of Keycloak | `UNAVAILABLE` |
| The calling service cannot get its token | `503` or `504` with `keycloak` as the dependency ([0016](0016-error-origin.md)) |
| The calling service has a wrong secret | `500`: its configuration is wrong |

Rejected:

- **Forwarding the token of the user:** it does not exist in events and webhooks, and it can expire in the middle of a chain of calls.
- **The default of Spring Boot:** it accepts any valid token of the realm, also the ones of the users.
- **One audience per service:** it needs a scope in Keycloak for each pair of services.

## Consequences

- A new call between services needs a rule in `GrpcAccessRules` of the called service.
- Without audiences, a token of `order-service` is valid in every service that accepts `order-service`. It lasts 5 minutes and never leaves our services.
- The calls are not encrypted. The gRPC ports must be reachable only from the internal network, never through Traefik.
- The secrets are read only when the realm is imported. To change one later, change it in Keycloak and in the service.
