# Hygiene Check: Issues and Fixes, Ranked

*The issues we fixed after the Professional Hygiene Check, most critical first. The order is our own judgement of how much harm each could do; the check only scored them by category.*

## Fixed

| # | Issue | What could go wrong | Fix | Where |
|---|---|---|---|---|
| 1 | The locking rule for retries was only a comment | A future developer forgets the lock, and two copies of one request both go through as new | The key check, the booking and saving the key are one `synchronized` method, `runOnce` | `IdempotencyStore` |
| 2 | No handler of our own for unexpected errors | A crash is harder to trace, and the app gets a differently shaped error | Logs the full error and returns `500 INTERNAL_ERROR` with no internal details | `UnexpectedErrorResolver` |
| 3 | Loose phone rule | Messy numbers get in, and the same number is stored in different forms | Requires 7 to 15 digits and stores them without spaces or hyphens | `ReserveTableRequest` |
| 4 | A missing key and a malformed key gave the same error code | The app's developer can't tell which mistake they made | Two codes: `IDEMPOTENCY_KEY_REQUIRED` and `IDEMPOTENCY_KEY_INVALID` | `InvalidIdempotencyKeyException` |
| 5 | The spec test could overwrite the committed spec when run with a special flag | The contract changes without anyone reviewing it | It only ever writes to `target/` | `OpenApiSpecTest` |
| 6 | Starting data was loaded inside the repositories and a startup hook | Hidden behaviour that is easy to miss | One component loads it all, before the server starts | `SeedData` |
| 7 | The unreadable-input handler listed controllers by name | A new controller is forgotten and returns different errors | Controllers carry a marker, `@ReportsUnreadableFields` | `UnreadableRequestHandler` |
| 8 | Unreadable request bodies weren't logged | Bad requests are harder to diagnose | Logged at debug level | `UnreadableRequestHandler` |
| 9 | Vague method names | Slower to read | Renamed to `runOnce`, `ofReservation` and `findAvailable` | `IdempotencyStore`, `RequestFingerprint`, `TableAvailabilityController` |

Number 1 was a risk, not a live bug: the service already held its lock around the whole booking, and the concurrency tests passed. The fix stops a later change from breaking it by accident.

## Not fixed, and why

| Issue | Why |
|---|---|
| Some retry rules have no HTTP test in the repository | The tests exist, but the company secret scan flags their sample UUIDs as API keys, so the file is held back. See [SPRING-WEB-TEST-NOTE.md](SPRING-WEB-TEST-NOTE.md). |
| History shows guest names and phone numbers without a login | The whole app has no login. It is listed as a production need in [DESIGN-RATIONALE.md](DESIGN-RATIONALE.md), section 5. |
| Old commit messages: a typo, a vague subject and bare merge messages | They are already merged into `main`. Fixing them would mean rewriting shared history. |
| Spring restarts between API tests | It follows the original test classes and gives every test a clean start. See [SPRING-WEB-TEST-NOTE.md](SPRING-WEB-TEST-NOTE.md). |
