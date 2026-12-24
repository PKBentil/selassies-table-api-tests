# Test note: what is and isn't covered

**83 tests, all passing.** They trigger all 36 of the responses in the contract, across all 13 endpoints. No API code was
changed to make a test pass.

## What the tests show

| The owner's worry | What we found | Tests |
|---|---|---|
| A diner taps twice and gets two bookings | The new reserve route makes **one** booking, even when 20 copies arrive at once | RT-01, RT-02 |
| Two parties get the same table | On the new route, exactly **one** of 20 diners gets it. The other 19 are refused | CF-01, CF-02 |
| A change quietly breaks the booking app | Every response is checked against the contract. A renamed or missing field fails the run | All |

The two rush tests, RT-02 and CF-02, run 40 rounds each. One round isn't enough: it caught an API without locks in only
2 of 6 runs. With 40 rounds, all 12 runs caught it.

We also checked that the tests can fail. Four copies of the API, each broken in a different way, are all noticed. GitHub
repeats that check on every push.

## What the owner should know now

**The old booking route can still double-book.** Two tests record this. They pass, because the contract allows it today.

| ID | Risk |
|---|---|
| KR-01 | `POST /api/reservations` accepts a table that is already taken |
| KR-02 | `PUT /api/reservations/{id}` can move a booking onto a taken table |

So a green run does **not** mean double bookings are impossible. It means the new route prevents them. Until the booking app
stops using the old route, the risk is real.

## What isn't tested

| Gap | Why, and what it means |
|---|---|
| **Data after a restart** | The API keeps everything in memory, so a restart loses every booking. There is nothing to test until it has a database. |
| **Several copies of the API at once** | We test one copy. The locks work inside one copy only, so two copies could double-book. |
| **Speed and heavy load** | Twenty requests at once show that the answers are right, not how fast they are. |
| **Login and permissions** | The API has none. Anyone who can reach it can read guests' names and phone numbers. |
| **Keys forgotten after 24 hours** | This needs a second copy of the API with a shorter setting. A retry more than a day later counts as a new request. |
| **The 500 error** | We know of no request that causes one. |
| **Removing a table that has bookings** | The contract doesn't say what should happen, so there is no right answer to check. The owner should decide. |

## Limits of the tests themselves

- **The rush tests rely on timing.** They are very likely to catch a missing lock, but can't promise it.
- **They trust the contract.** If `docs/openapi.yaml` is wrong, the tests agree with the mistake.
- **They are stricter than the contract in one way.** It marks no response field as required, so the suite requires every
  field it lists. An API that left out an optional field would fail here.
