# Rationale: why the suite is built this way

## Why these scenarios

We started from what would cost the restaurant most, not from the list of endpoints.

1. **Double booking and duplicate bookings.** Two parties at one table is the worst evening the owner can have. These have
   the most detailed tests and run first.
2. **The rules around them.** A sitting lasts two hours, so we test one minute inside that limit and exactly on it.
   Mistakes tend to hide at such edges.
3. **Every other endpoint.** Each has a successful request and the refusals its contract lists, because the booking app
   relies on both.

Each critical rule is tested twice: one request after another, and 20 at the same moment. The second matters because an
API can have every rule right and still double-book when requests overlap. With the locks removed, **only** the two rush
tests failed. Without them, that API would have passed.

## Why these assertions

- **We look at what was really booked.** After a booking test, we read the list of reservations back. An API could answer
  "refused" and still save the booking.
- **We check the error's `code`, not its wording.** The app acts on the code. The wording is for people, and may improve.
- **The contract check is automatic.** It runs on every response, so nobody can forget it when adding a test.
- **Extra fields are allowed, missing ones aren't.** A new field doesn't hurt the booking app. A missing one does.

## How the suite takes in the waitlist without a rewrite

| When the waitlist... | What changes in the suite |
|---|---|
| adds a field to a response | Nothing |
| adds a new route | Add a test class. The contract check covers it once the route is in `docs/openapi.yaml` |
| adds a status, such as `WAITLISTED` | Add it to `docs/openapi.yaml`. No test changes |
| needs its own test data | Add it to `TestData`. The address, headers and shared steps are in one place, `ApiTest` |

**We tried it.** We added waitlist fields to three responses, two new statuses and a waitlist route to a scratch copy of
the API. All 83 tests passed with no change. That copy had no waitlist *behaviour*, so it shows that additions are safe,
not that the waitlist works.

**One thing will need a decision.** CF-06 and AV-03 say that a cancelled table is free for anyone. If the waitlist offers it
to the next diner first, that rule changes for tables with a waitlist. Both tests use a table nobody is waiting for, so
they should still pass, and the new rule gets tests of its own.

## The improvement: tests for the tests

**What it does.** On every push, GitHub breaks four copies of the API on purpose and checks that the right tests fail.

**Why the owner should care.** A green tick only says that nothing was found. This shows that a double booking *would* be
found. If someone later weakens a key test, this check fails and says so.

**What it costs.** About three minutes per push, alongside the main run, so nobody waits longer for the main result. When
the API's code changes, a patch may need updating. The check says which one.

## Other choices

| Choice | Why |
|---|---|
| Each test makes its own table | The API has no reset. This way, tests can run in any order and never affect each other |
| Dates are worked out on each run | A fixed date would one day be in the past and break the suite |
| A separate Maven project | The tests see only what the booking app sees: requests and responses |
| Docker | The suite runs the same way on a laptop and on GitHub |
| Exact versions everywhere | The same commit gives the same result next month |
