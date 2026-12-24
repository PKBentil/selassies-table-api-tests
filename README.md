# Selassie's Table: API tests

[![API tests](https://github.com/PKBentil/selassies-table-api-tests/actions/workflows/api-tests.yml/badge.svg?branch=main)](https://github.com/PKBentil/selassies-table-api-tests/actions/workflows/api-tests.yml)
[![Broken copies](https://github.com/PKBentil/selassies-table-api-tests/actions/workflows/broken-copies.yml/badge.svg?branch=main)](https://github.com/PKBentil/selassies-table-api-tests/actions/workflows/broken-copies.yml)

An automated test suite for the restaurant's reservation API, built for the **API Testing Fundamentals** lab. It runs on
every push and fails if a change breaks the contract, or lets the new reserve route double-book a table or book the same
diner twice.

**Run it** (needs only Docker):

```bash
docker compose -f api-tests/compose.yaml up --build --exit-code-from tests
```

The report is then at `api-tests/results/allure-report/index.html`.

| What | Where |
| --- | --- |
| Test plan | [api-tests/docs/TEST-PLAN.md](api-tests/docs/TEST-PLAN.md) |
| Test note: what is and isn't covered | [api-tests/docs/TEST-NOTE.md](api-tests/docs/TEST-NOTE.md) |
| Rationale, the waitlist and the improvement | [api-tests/docs/RATIONALE.md](api-tests/docs/RATIONALE.md) |
| Sample Allure reports | [api-tests/sample-reports](api-tests/sample-reports) |
| How to run the tests and read the report | [api-tests/README.md](api-tests/README.md) |
| The REST Assured tests | [api-tests/src/test/java](api-tests/src/test/java/com/selassies/apitests) |
| Postman collection | [api-tests/postman](api-tests/postman) |
| Dockerfile | [api-tests/Dockerfile](api-tests/Dockerfile) |
| Pipeline | [.github/workflows](.github/workflows) |

The API itself, everything in `src/main/`, was written in the previous lab (Spring Web Fundamentals). This lab tests it and
changes none of it. The rest of this page describes it.

---

# The API being tested

The layered Spring Boot API (Spring Boot 4.1, JDK 21) that Selassie's Table's booking app
uses, extended for the **Spring Web Fundamentals** applied lab with a retry-safe
**reserve-a-table** feature, reservation history and a table-availability search.
It stores data in memory.

## The API's documents

| Document | What it covers |
| --- | --- |
| [docs/DESIGN-NOTE.md](docs/DESIGN-NOTE.md) | The API design: resources, URIs, verbs, status codes, and exactly what happens when the same request arrives twice |
| [docs/DESIGN-RATIONALE.md](docs/DESIGN-RATIONALE.md) | Why this retry mechanism and these status codes, how the waitlist fits without a rewrite, and the improvement's business case |
| [docs/SPRING-WEB-TEST-NOTE.md](docs/SPRING-WEB-TEST-NOTE.md) | The previous lab: what the API's own tests prove, and what they don't |
| [docs/HYGIENE-FIXES.md](docs/HYGIENE-FIXES.md) | The hygiene-check issues, ranked by how critical they were, with the fix for each |
| [docs/openapi.yaml](docs/openapi.yaml) | The API contract, error shapes included. A test keeps it in step with the code. |

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs all the tests
```

The interactive API description is at `http://localhost:8080/swagger-ui.html`.

`OpenApiSpecTest` fails if the API no longer matches `docs/openapi.yaml`, and saves what the API
now publishes to `target/openapi.yaml`. After a deliberate change to the API, review that file and
copy it over `docs/openapi.yaml`.

## Reserving a table

```bash
curl -i -X POST http://localhost:8080/api/tables/3/reservations \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"date":"2027-01-15","time":"19:30","partySize":2,"guestName":"Yaa Boateng","phone":"0209988776"}'
```

Make one new UUID per booking attempt and send the **same** UUID on every retry of it.
A retry gets the original `201` back with `Idempotent-Replayed: true` and creates nothing.

## The endpoints

**New**

| Method | Path | What it does |
| --- | --- | --- |
| POST | `/api/tables/{tableId}/reservations` | Reserve a table. Needs an `Idempotency-Key` header (a UUID). 201, 400, 404, 409 or 422. |
| GET | `/api/tables/availability?date=&time=&partySize=` | Tables free and big enough for that sitting, smallest first |
| GET | `/api/reservations/{id}/history` | Every change to a reservation, including after it was cancelled |

**Existing** (same paths, bodies and status codes as before)

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/tables` | List the tables |
| GET | `/api/tables/{id}` | Fetch one table |
| POST | `/api/tables` | Add a table |
| PUT | `/api/tables/{id}` | Change a table |
| DELETE | `/api/tables/{id}` | Remove a table |
| GET | `/api/reservations` | List reservations (optional `?date=YYYY-MM-DD`) |
| GET | `/api/reservations/{id}` | Fetch one reservation |
| POST | `/api/reservations` | Make a reservation. **Deprecated:** use `POST /api/tables/{tableId}/reservations`. Sunset 30 June 2027. |
| PUT | `/api/reservations/{id}` | Change a reservation |
| DELETE | `/api/reservations/{id}` | Cancel a reservation. It is kept, marked cancelled, and stays in its history. |
