# Design Rationale: Reserve-a-Table

*Why the feature is built the way it is. The design itself is in [DESIGN-NOTE.md](DESIGN-NOTE.md), the contract in [openapi.yaml](openapi.yaml), and what the tests do and don't prove in [SPRING-WEB-TEST-NOTE.md](SPRING-WEB-TEST-NOTE.md).*

## 1. The retry mechanism

**The problem.** A diner taps "Book", the network drops before the reply arrives, and the app sends the request again. The server can't tell that second request from a new one unless the client says so. The owner's rule is "never a duplicate on retry", and the diner must still be told their booking worked.

**What we chose: an `Idempotency-Key` header plus a slot check.** The app makes a new UUID for each booking attempt and sends the same UUID on every retry of that attempt. The server remembers each key that produced a 201, with a fingerprint of the request, and replays that 201 when the key comes back.

The two checks answer different questions:

- **The key** answers "have I already done this exact request?" It identifies the *attempt*.
- **The slot check** answers "is this table free?" It protects the *table*, whoever is asking.

Neither is enough alone. With only the slot check, a retry of a booking that succeeded would hit its own reservation and get a 409, so a diner who has a table would be told they don't. With only the key, two different diners with two different keys could both book the same table.

**Alternatives we turned down:**

| Option | Why not |
|---|---|
| Spot duplicates by their content (same table, time and phone) | Can't tell a retry from a genuine second request, and quietly merging them hides mistakes. A key states the client's intent instead of guessing it. |
| `PUT /api/reservations/{client-made-id}` | Idempotent by HTTP's own rules, but it would change how reservation ids work. The booking app and the existing routes use server-made numeric ids. |
| Return 409 on a retry and let the app work it out | Pushes the problem onto every client, and the diner sees an error for a booking that succeeded. |

**The details, and why:**

- **The header name and codes follow the IETF draft** *The Idempotency-Key HTTP Header Field*, used by Stripe and others. Client developers may already know it.
- **A UUID is required** so that keys from different phones can't collide by accident. Anything else is refused with 400 rather than guessed at: `IDEMPOTENCY_KEY_REQUIRED` when it's missing, `IDEMPOTENCY_KEY_INVALID` when it isn't a UUID, so the app's developer can tell which bug they have.
- **The fingerprint covers the table id and every body field.** The same key with a different request is a client bug, so it gets **422 `IDEMPOTENCY_KEY_REUSED`** instead of silently replaying a different booking.
- **Only 201s are remembered.** A 409 or 422 depends on the state at that moment. If the clashing booking is cancelled, a retry should succeed rather than replay an out-of-date refusal.
- **The key check and the save can't be separated.** Without a lock around both, two copies of the same request arriving together could both miss the key and both save. `IdempotencyStore.runOnce` does the look-up, the booking and remembering the result in one `synchronized` method, so no caller can forget the lock. A test sends four copies at once, a thousand times over, and always gets one reservation.
- **Keys last 24 hours.** That is far longer than any realistic retry window, and the store doesn't grow forever. After that, the slot check still stops a duplicate.

## 2. The status codes

The rule we followed: **the code tells the client what to do next.**

| Code | Means | What the client does |
|---|---|---|
| **201** + `Location` | Booked, or a replay of a booking already made | Show the confirmation. `Location` points at the reservation. |
| **400** | The request is malformed: a missing field, a time in the past, no key | Fix the input. `fields` names each problem, so the app can mark the right box. |
| **404** | The table doesn't exist | Pick another table. |
| **409** | The table is taken for an overlapping sitting | Pick another time or table. The state may change later, which is what 409 is for. |
| **422** | The request is well formed but can't be carried out: a party too big for the table, or a key reused with a different request | Change the request. Retrying it unchanged will never work. |
| **500** | Something failed that nobody planned for. It is logged with its stack trace; the body says only that it was our fault. | Retry later with the same key. That is safe, because only a success is remembered. |

Three choices worth defending:

- **Party too large is 422, not 409.** 409 means "conflicts with the current state", and that state can change (a booking can be cancelled). A party of eight will never fit a four-seat table, however long the diner waits.
- **Party too large is 422, not 400.** The body is valid on its own. It only fails against this particular table, which the server knows and the validator doesn't.
- **Every error has a stable `code`** (`TABLE_ALREADY_BOOKED`, `PARTY_TOO_LARGE`, and so on) next to the human message. Apps can branch on the code without parsing English. It was added to the existing `ApiError` shape, so existing clients see nothing missing.

A 409 tells the diner which slot clashed, never who holds it, so one diner's name and phone never reach another.

## 3. Why the waitlist won't need a rewrite

The waitlist is "when a table frees up, offer it to the next diner who wanted it". The pieces it needs are already in place:

- **Status decides who holds a slot.** The clash check asks `status.holdsSlot()`, never "is it confirmed?". The waitlist adds `WAITLISTED` (holds nothing) and `OFFERED` (holds the slot while the offer is open), each with its own answer. The booking code and its tests don't change.
- **Cancelling is an event, not a delete.** Every change writes a `ReservationEvent`, and cancelled rows stay. A `CANCELLED` event is the trigger to offer the slot to the next diner, and the history shows who was offered what and when.
- **"Is this slot free?" lives in one place** (`SlotAvailability`). Booking, the availability endpoint and a future waitlist all ask the same question in the same way, so they can't disagree.
- **Idempotency is a separate component.** `POST /api/waitlist-entries` can use the same key handling from day one.
- **The contract is additive.** The waitlist is a new resource with the same error shape and codes. Nothing the booking app depends on changes.

## 4. The improvement: the availability endpoint

`GET /api/tables/availability?date=&time=&partySize=` lists the tables that are free and big enough, smallest first.

**Business value.** Without it, the only way to find a free table is to try to book and fail. On a busy Friday a diner can hit several 409s in a row, and that's when they book somewhere else. With it, the app shows only what can be booked: fewer abandoned bookings, fewer failed writes, and a quick "what's left tonight?" view for staff. Offering the smallest suitable table first keeps large tables free for large parties, so the restaurant seats more covers.

**Why it can't drift from booking.** It uses the same capacity rule and the same slot check as reserve, and a test checks that whatever it lists, reserve accepts. It is advisory: another diner can take the table between the two calls, so booking can still return 409, and the spec says so.

## 5. What production would need

These choices fit a single in-memory instance, which is what this app is. Before real traffic:

- **A database.** Today reservations, history and keys live in memory and **are lost on restart**. The owner's "history never lost" rule needs persistent storage.
- **Database guarantees instead of a JVM lock.** One `synchronized` block only protects one instance. With two or more, the clash rule must be a database constraint (for example a PostgreSQL exclusion constraint on table and time range where the status holds a slot), and the key must be unique in its own table.
- **Login and access control.** History shows guest names and phone numbers, as the existing GETs already do.
- **Retiring the legacy `POST`.** Until the sunset date (30 June 2027) it can still double-book, because refusing a clash would change its contract. The `Deprecation`, `Sunset` and `Link` headers tell clients where to move.
