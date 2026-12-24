# API test plan: Selassie's Table

## 1. Purpose

Show that the reservation API does what its contract says, and fail loudly when a change breaks it. Above all, the suite
must catch two failures:

| What must never happen | Proved by |
|---|---|
| A repeated create request makes a second reservation | **RT-01** (one after another) and **RT-02** (at the same moment) |
| A table is given to two parties at once | **CF-01** (one after another) and **CF-02** (at the same moment) |

## 2. What we test against

| | |
|---|---|
| API | The Spring Boot app in this repository, built from the same commit as the tests |
| Contract | [`docs/openapi.yaml`](../../docs/openapi.yaml) |
| Address | `http://localhost:8080` unless `API_BASE_URL` says otherwise |

The suite lives in `api-tests/`, apart from the app. We never change the app's code (`src/`) to make a test pass. If a
test finds a problem, we report it.

To start the API by hand (Java 21 or later, and Maven), run this in the repository's root folder:

```
mvn spring-boot:run
```

## 3. Tools

| Tool | Used for |
|---|---|
| Postman | Exploring the endpoints and checking them by hand |
| REST Assured with JUnit | The automated suite, built with Maven |
| JSON Schema validator | Checking each response body against `docs/openapi.yaml` |
| Allure | The report the owner reads |
| Docker and GitHub Actions | Running the suite on every push |

Exact versions are fixed in `pom.xml`.

## 4. Rules every test follows

1. **Make your own data.** The API keeps its data while it runs and has no reset. Each test creates its own table, so it
   can run alone, in any order and more than once. Never rely on the tables the API starts with.
2. **Use future dates, worked out when the test runs.** Take today's date in the `Africa/Accra` time zone and add 30
   days. Fixed dates eventually become past dates.
3. **Create a new UUID for each booking attempt.** Reuse it only when the test is about a retry.
4. **Filter lists by your own table.** Other tests may have added bookings.
5. **Write each test as given / when / then.**

### What "check the response" means

For every response, check all of these:

- the **status code**
- the **headers** that matter: `Content-Type` on every body, and `Location` on every 201. Fetching the `Location`
  must return what was just created.
- the **shape**: the body matches the contract's schema
- the **values**: every field the contract lists is present and right

The suite checks the shape of **every** response by itself, and fails on a status the contract doesn't list. The contract
doesn't mark any response field as required, so on its own it would accept an empty `{}`. The suite therefore treats
every field the contract lists as required.

**Extra fields are allowed.** The waitlist will add some, and they must not break an unrelated test. So never compare the
whole raw body.

### The two error shapes

| Name | Fields to check | Used by |
|---|---|---|
| `ApiError` | `timestamp`, `status`, `error`, `code`, `message`, `fields` | Every 404, 409 and 422, and any 400 where a value breaks a rule |
| `DefaultError` | `timestamp`, `status`, `error`, `path` | The original routes, when a value can't be read at all |

Check `code`, and the names inside `fields`. Don't check the exact wording of `message`: it is written for people and
may change.

## 5. Standard test data

Unless a scenario says otherwise:

| Item | Value |
|---|---|
| Table | label `QA table`, 4 seats, area `QA` |
| Booking | 30 days from today, `19:00`, party of 2, guest `Ama Mensah`, phone `024 400 0111` |
| Second diner | Same table, date and time, guest `Kofi Boateng`, phone `024 400 0222`, a new key |
| Unknown ID | `999999999` |
| Unreadable ID | `abc` |
| Malformed JSON | `{` |

## 6. Scenarios

"Reserve" means `POST /api/tables/{tableId}/reservations` with an `Idempotency-Key` header. "Old create" means the
deprecated `POST /api/reservations`.

### 6.1 Safe to retry (critical)

| ID | Do this | Expect |
|---|---|---|
| RT-01 | Reserve. Send the identical request again with the same key | Both 201, with the same `id`, body and `Location`. Only the second has `Idempotent-Replayed: true`. The list for that date shows **one** reservation for the table. Its history shows one `CREATED` event |
| RT-02 | Send 20 identical requests at once, with the same key. Repeat for 40 rounds | Every round: all 201 with the same `id`. Exactly one has no `Idempotent-Replayed` header. **One** reservation in the list |
| RT-03 | Reserve. Repeat with the same key but a party of 3 | 422 `IDEMPOTENCY_KEY_REUSED`. The first reservation is unchanged |
| RT-04 | Reserve. Repeat with the phone written as `0244000111` | 201 with the same `id`, because it's the same number |
| RT-05 | The second diner is refused (CF-01). Cancel the first booking. The second diner retries with their same key | 201 with a new `id` and no replay header, because refusals aren't remembered |
| RT-06 | Reserve with no key | 400 `IDEMPOTENCY_KEY_REQUIRED`, `fields` names `Idempotency-Key`, nothing is booked |
| RT-07 | Reserve with the key `not-a-uuid` | 400 `IDEMPOTENCY_KEY_INVALID`, `fields` names `Idempotency-Key`, nothing is booked |

Why 40 rounds: the moment in which a careless API double-books is very short. Against a copy of the API with its locks
removed, a single round caught the problem in only 2 of 6 runs. With 40 rounds, all 12 runs caught it, by round 6 at the
latest.

### 6.2 Table already taken (critical)

| ID | Do this | Expect |
|---|---|---|
| CF-01 | Reserve. The second diner reserves the same table and time | 409 `TABLE_ALREADY_BOOKED`. The list still shows only the first diner's reservation, unchanged |
| CF-02 | 20 diners, each with their own key, reserve the same table and time at once. Repeat for 40 rounds | Every round: exactly one 201 and nineteen 409. **One** reservation in the list |
| CF-03 | Booked at 19:00. Try 17:01 and 20:59 | Both 409, because a sitting lasts two hours |
| CF-04 | Booked at 19:00. Try 17:00 and 21:00 | Both 201 |
| CF-05 | Reserve the same time at a different table | 201 |
| CF-06 | Reserve, cancel, then the second diner reserves the same slot | 201 |
| CF-07 | Book a slot with old create, then reserve the same slot | 409, because old bookings count too |

### 6.3 Reserve a table

| ID | Do this | Expect |
|---|---|---|
| RV-01 | Reserve with the standard data | 201. `Location` points to the new reservation. All details match, `phone` is `0244000111`, `status` is `CONFIRMED`, `createdAt` is about now, and there is no replay header |
| RV-02 | Party of 4 at a table with 4 seats | 201 |
| RV-03 | Party of 5 at a table with 4 seats | 422 `PARTY_TOO_LARGE` |
| RV-04 | Send `{}` | 400 `VALIDATION_FAILED`, `fields` names `date`, `time`, `partySize`, `guestName` and `phone` |
| RV-05 | One bad value at a time: party of 0, party of 21, blank name, name of 101 letters, phone `12345`, date `soon` | 400 `VALIDATION_FAILED`, `fields` names only that field |
| RV-06 | Date set to yesterday | 400 `VALIDATION_FAILED`, `fields` names `date` |
| RV-07 | Malformed JSON | 400 `VALIDATION_FAILED` as an `ApiError` |
| RV-08 | Unknown table ID | 404 `TABLE_NOT_FOUND` |
| RV-09 | Unreadable table ID | 400 `VALIDATION_FAILED`, `fields` names `tableId` |

### 6.4 Reservations

| ID | Endpoint | Do this | Expect |
|---|---|---|---|
| RS-01 | `GET /api/reservations` | List them all | 200, and it contains the new reservation |
| RS-02 | `GET /api/reservations?date=` | Book two dates, ask for one | 200, with only that date's reservation |
| RS-03 | `GET /api/reservations?date=soon` | Unreadable date | 400 `DefaultError` |
| RS-04 | `GET /api/reservations/{id}` | Fetch a new reservation | 200 with every detail right |
| RS-05 | `GET /api/reservations/{id}` | Unknown ID | 404 `RESERVATION_NOT_FOUND` |
| RS-06 | `GET /api/reservations/{id}` | Unreadable ID | 400 `DefaultError` |
| RS-07 | `POST /api/reservations` | Old create, valid | 201 with `Location`, and the `Deprecation`, `Sunset` and `Link` headers. `Link` points to the new route for that table |
| RS-08 | `POST /api/reservations` | Blank name, blank phone and party of 0 | 400 `VALIDATION_FAILED`, `fields` names all three |
| RS-09 | `POST /api/reservations` | Malformed JSON | 400 `DefaultError` |
| RS-10 | `POST /api/reservations` | Unknown table | 404 `TABLE_NOT_FOUND` |
| RS-11 | `PUT /api/reservations/{id}` | Change the time, party and name | 200 with the new values, and fetching it again shows them |
| RS-12 | `PUT /api/reservations/{id}` | Party of 0 | 400 `VALIDATION_FAILED`, and the reservation is unchanged |
| RS-13 | `PUT /api/reservations/{id}` | Malformed JSON | 400 `DefaultError` |
| RS-14 | `PUT /api/reservations/{id}` | Unknown reservation | 404 `RESERVATION_NOT_FOUND` |
| RS-15 | `PUT /api/reservations/{id}` | Unknown table | 404 `TABLE_NOT_FOUND` |
| RS-16 | `DELETE /api/reservations/{id}` | Cancel | 204 with no body. It then returns 404 and is gone from the list |
| RS-17 | `DELETE /api/reservations/{id}` | Cancel twice, and an unknown ID | 404 `RESERVATION_NOT_FOUND` |
| RS-18 | `DELETE /api/reservations/{id}` | Unreadable ID | 400 `DefaultError` |

### 6.5 Reservation history

| ID | Do this | Expect |
|---|---|---|
| HS-01 | Reserve, change, cancel, then get the history | 200 with `CREATED`, `UPDATED`, `CANCELLED` in that order. The first has source `RESERVE_API` and the key that was sent. The others have `LEGACY_API` and no key |
| HS-02 | Unknown ID | 404 `RESERVATION_NOT_FOUND` |
| HS-03 | Unreadable ID | 400 `VALIDATION_FAILED`, `fields` names `id` |

### 6.6 Tables

| ID | Endpoint | Do this | Expect |
|---|---|---|---|
| TB-01 | `GET /api/tables` | List them | 200, and it contains the new table |
| TB-02 | `GET /api/tables/{id}` | Fetch a new table | 200 with every detail right |
| TB-03 | `GET /api/tables/{id}` | Unknown ID, then unreadable ID | 404 `TABLE_NOT_FOUND`, then 400 `DefaultError` |
| TB-04 | `POST /api/tables` | Valid | 201 with `Location` |
| TB-05 | `POST /api/tables` | Blank label, blank area and 0 seats | 400 `VALIDATION_FAILED`, `fields` names all three |
| TB-06 | `POST /api/tables` | Malformed JSON | 400 `DefaultError` |
| TB-07 | `PUT /api/tables/{id}` | Change every value | 200, and fetching it again shows them |
| TB-08 | `PUT /api/tables/{id}` | 0 seats, then malformed JSON | 400 `VALIDATION_FAILED`, then 400 `DefaultError` |
| TB-09 | `PUT /api/tables/{id}` | Unknown ID | 404 `TABLE_NOT_FOUND` |
| TB-10 | `DELETE /api/tables/{id}` | Remove | 204 with no body, then fetching it returns 404 |
| TB-11 | `DELETE /api/tables/{id}` | Unknown ID, then unreadable ID | 404 `TABLE_NOT_FOUND`, then 400 `DefaultError` |

### 6.7 Free tables

| ID | Do this | Expect |
|---|---|---|
| AV-01 | Create tables with 2, 4 and 6 seats. Search for a party of 3 | 200. The 4-seat and 6-seat tables are there and the 2-seat one isn't. The whole list goes from fewest seats to most |
| AV-02 | Reserve a table, then search that date and time | 200 without that table |
| AV-03 | Cancel that booking, then search again | 200 with that table |
| AV-04 | Send no search values | 400 `VALIDATION_FAILED`, `fields` names `date`, `time` and `partySize` |
| AV-05 | Party of 0, party of 21, and yesterday's date | 400 `VALIDATION_FAILED`, `fields` names the bad value |

## 7. Known risks in the API

These are allowed by the contract, so the suite won't fail on them. The owner should know about them.

| ID | Risk | How we cover it |
|---|---|---|
| KR-01 | Old create accepts a table that's already taken, so **it can still double-book** | One test records it: 201 |
| KR-02 | Changing a reservation can move it onto a taken slot | One test records it: 200 |

If either test fails because the API now refuses, that's good news. Update the contract and the test together.

## 8. Not tested

The [test note](TEST-NOTE.md) explains these, and lists the limits of the suite itself.

- **What happens after a restart.** The API keeps everything in memory, so its data is lost.
- **Speed and heavy load.** Twenty requests at once check correctness, not performance.
- **Login and permissions.** The API has none.
- **The 500 error.** We know of no request that causes one.
- **Keys being forgotten after 24 hours.** It would need a second copy of the API with a shorter setting.

## 9. When it runs

On every push, GitHub Actions builds the API from that commit, starts it, and runs the whole suite against it in
Docker. So any change to the API or to the tests is checked before it can reach the booking app.

Any failed test fails the run. The Allure report is saved with every run, passed or failed.

A second workflow tests the suite itself. It breaks copies of the API in four ways and checks that the named tests fail:
CF-01, CF-02, RT-01, RT-02 and TB-02. See `api-tests/broken-copies/`.

The suite is finished when every scenario above is automated and passing, except those in section 8.
