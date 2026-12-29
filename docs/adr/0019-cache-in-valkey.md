# 0019. Cache in Valkey

- **Status:** Accepted
- **Date:** 2026-12-29
- **Issue:** #17

## Context

The store asks for the categories on every page, and the list needs a count of the products. It changes only when an admin changes something. More lists like this one will come.

## Decision

- **A cache is optional.** If Valkey fails, the data comes from the database and the request goes on. The failure counts in `dependency_errors_total{dependency="cache"}`, and its alert goes to ntfy ([0016](0016-error-origin.md)).
- **The log has one `ERROR` line per minute at most,** without the stack trace. The other dependencies write a `WARN` for each failed request, but here no request fails, and every one would write two.
- **It never makes a request wait.** A command waits 500 ms at most, and fails at once when there is no connection. Valkey is not part of the health check of the service.
- **The use case cleans it, after the commit.** Before the commit, another request would store the old data again.
- **Every entry expires,** the categories in 5 minutes. This covers the cases where the cleaning fails.
- **Writes and deletes are immediate.** By default Spring does them in the background, and a failure would be lost.
- **JSON, with one type per cache.** An entry that cannot be read counts as a failure and is written again.
- **Keys start with the service:** `catalog:categories::shown`. All the services share one Valkey.
- **Only responses that are the same for everyone** go to the cache, never data of a user.

Rejected:

- **A cache in the memory of the service:** with two instances, only one would be cleaned.
- **Java serialization, the default of Spring:** it breaks when a class changes, and it is not safe with data that someone else can write.

## Consequences

- When Valkey hangs, a request that uses the cache takes up to one second more.
- After a failed cleaning, or a read at the same moment as a change, the store can show the old list for up to 5 minutes.
- A change in the products must clean the categories too (#6).
- The cart is not a cache: Valkey is the only place where it is kept (#16). Its rules are different.
