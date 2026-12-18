# Kakum Lodge: Book a Cabin API Design

**Status:** $\color{darkgoldenrod}\textsf{In progress}$ Overlap rule, idempotent booking, history, pricing, the availability calendar and partial updates are built.

## The problem

- **Retries create duplicates:** a reply gets lost, the app resends, and the API books twice.
- **Overlaps are accepted:** nothing stops two bookings of one cabin on the same dates.

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/cabins/{cabinId}/bookings` | Book a cabin. Requires an `Idempotency-Key` header |
| GET | `/api/bookings/{id}/history` | Every event for a booking, even after it is cancelled |
| PATCH | `/api/bookings/{id}` | Change only some fields of a booking |

- **Request:** `checkIn`, `checkOut`, `guests`, `guestName`, `phone`. The cabin comes from the path.
  `phone` must be 7 to 20 digits or spaces, with an optional leading `+`, so free text cannot
  be stored and echoed back to other clients.
- **Response:** today's booking fields plus `price`: each night's rate and the total. Adding a
  field is backward compatible, so the old endpoints return it too. No `status` field: a
  booking that exists is always confirmed, and a cancellation lives in its history.
- **Existing endpoints keep their paths, bodies and codes,** with one deliberate change: the
  old POST and PUT now refuse overlapping dates with a 409 (see below).

## Status codes

| Code | When |
|---|---|
| 200 | History found |
| 201 | Booked, with `Location: /api/bookings/{id}`. A retry gets the same 201 back |
| 400 | Missing, blank or over-long key, invalid field, check-out not after check-in, or too many guests |
| 404 | Unknown cabin or booking |
| 409 | Dates overlap a booking: the guest picks other dates |
| 422 | Key reused for a different request: a bug in the app |

Every error uses the existing `ApiError` body.

- **A malformed JSON body is a 400 in the same shape.** When Jackson can tell which field was
  wrong, such as `"guests":"three"` or the date `2027-13-01`, `fields` names it. Broken
  JSON syntax has no field to name, so `fields` is empty.

- **Why 422, not 409:** 409 tells the app "these dates are taken, pick others", which would be
  false. The body is valid, so it is not a 400 either. The IETF draft for the
  `Idempotency-Key` header also uses 422 for this case.

## Preventing duplicates

The request body alone cannot tell a retry from a new booking: both look the same. Only the
client knows it is retrying, so the client names the attempt. The app generates an idempotency
key (a UUID) per booking attempt and sends the same key on every retry.

The server stores `key → (fingerprint, booking snapshot, savedAt)` for each key that produced
a booking.

- **The fingerprint** is a SHA-256 hash of the cabin id from the path plus every body field,
  joined in a fixed order. One comparison tells a true retry (same hash) from an app bug
  (different hash). It hashes the parsed request, not the raw JSON, so a retry with fields in
  another order or other spacing still matches. It lists fields explicitly rather than using
  `toString()`, so a later change to logging cannot drop a field from the check unnoticed.
- **The booking snapshot** replays the original 201 and its `Location`, even if the booking
  was changed since.
- **Limit:** a `|` inside a name could in theory make two requests hash alike. Accepted for a
  lodge. Prefixing each field with its length would remove it.

```mermaid
flowchart TD
  A["POST with key"] --> B{"Key seen before?"}
  B -- "yes, same request" --> C["201, original response"]:::good
  B -- "yes, different request" --> D["422"]:::bad
  B -- no --> G{"Dates free?"}
  G -- no --> H["409, key not saved"]:::bad
  G -- yes --> I["Save booking, history and key"]:::good
  I --> J["201"]:::good
  classDef bad fill:#ffebe9,stroke:#cf222e,color:#24292f
  classDef good fill:#dafbe1,stroke:#1a7f37,color:#24292f
```

- **Key first:** otherwise a retry would clash with its own booking and get a 409.
- **Only a success saves its key.** If a 409 saved the key, the guest's next try with new
  dates would get a 422 and be stuck.
- **One lock in the service** covers the key check, date check and save. `ConcurrentHashMap`
  makes each get and put safe, but not the gap between "check" and "save". Without the lock,
  two requests at the same moment could both see free dates and both book.
- **Why not `putIfAbsent` on the key store?** It would make the key claim atomic, but not the
  overlap check. That check reads every booking in the cabin before one is saved, so it
  needs a lock around the whole step anyway. One lock covers both.
- **The lock lives in the service** because only the service sees all three steps as one
  rule. The repository sees single operations. The controller only handles HTTP.
- **Keys are kept for 24 hours.** The window is set by how long a client might retry
  (seconds to minutes, or longer if a phone goes offline), not by the stay's dates.
- **A retry after 24 hours** is treated as a new request. Its own booking still holds the
  dates, so it gets a 409, not a second booking. The overlap check is the safety net: past
  the window the answer can mislead, but a duplicate is still impossible.
- **Trade-off:** the lock works on one server only. The data is in memory too, so the app
  runs as one instance anyway. Several servers would need a shared database, with a unique
  constraint on the key.

## Overlap rule

Two stays clash when `existing.checkIn < new.checkOut` and `new.checkIn < existing.checkOut`.
Checking in on the day another guest checks out is fine: the strict `<` allows it. With `<=`,
every cabin would lose a night between guests.

- **Assumption:** bookings are by night, with a fixed checkout and check-in time. So dates
  are enough, and times are a lodge policy, not data.
- **An update skips itself:** when PUT moves a booking, the check ignores that booking's own
  dates. Otherwise it would clash with itself.
- **The old POST and PUT get the check too.** Double booking is the bug the manager wants
  fixed, and it was never valid behaviour, so this is a bug fix, not a breaking change. The
  409 uses the same `ApiError` body the front desk already reads for 400 and 404. The
  existing tests still pass: they book cabin 3 in January 2027, and the seeded bookings are
  cabins 1 and 2 in December 2026.

## Partial updates (PATCH)

PUT needs the whole booking in the body. A guest who only wants new dates should not have to
resend their name and phone number.

- **`PATCH /api/bookings/{id}` takes only the fields to change,** as a JSON merge patch
  (RFC 7396). It accepts `application/merge-patch+json` and `application/json`.
- **A field left out, or sent as `null`, keeps its value.** Every booking field is required,
  so `null` cannot mean "remove" here.
- **The patch is merged onto the booking first, then the same rules as PUT run** on the
  result: check-out after check-in, the overlap check (skipping the booking itself), agreed
  rates kept, and a `CHANGED` event. PUT and PATCH share one method, so the rules cannot drift
  apart.
- **Fields that are sent must be valid:** `guests` at least 1, `guestName` not blank, and
  `phone` in the same format as a new booking.
- **Codes:** 200 with the changed booking, 400 for an invalid field or bad dates after the
  merge, 404 for an unknown booking or cabin, 409 for an overlap. An empty patch `{}` is a
  200 that changes nothing.

## History

- **An append-only log, kept apart from bookings:** events are only ever added, never changed
  or removed. Deleting a booking adds a `CANCELLED` event. Earlier events stay.
- **Each event is `CREATED`, `CHANGED` or `CANCELLED`, with a timestamp and a full snapshot**
  of the booking, price included. A snapshot stands alone, so a dispute ("I booked 3 nights,
  you charged me for 4") is settled by reading events, not replaying them. The cost is some
  repeated data, which is small here.
- **The old POST, PUT and DELETE write to it too,** with no change to their responses.
- **Events are written inside the booking lock,** right after the change they describe, so
  their order is the order the changes happened. A refused request (400, 404, 409, 422) and
  an idempotent retry write nothing.
- **`GET /api/bookings/{id}/history`** returns the events oldest first: 200 while the booking
  exists or has any events (a cancelled booking still has its history), 404 only for an id
  that never existed.
- **Limit:** the two seeded bookings predate the log, so their history starts empty (200, `[]`)
  until they change. No `CREATED` event is invented for them.
- **Price:** the snapshot gains the nightly rates once pricing is built.

## Ready for seasonal pricing

- **A `PricingPolicy` prices each night:** `rateFor(cabin, night)`. Today
  `FlatRatePricingPolicy` returns the cabin's rate. Seasonal pricing is a new class, with no
  change to booking code (open/closed). `SeasonalPricingApiTest` proves it: it swaps in a
  December peak policy and a stay from 30 Nov is priced 900 then 1500.
- **`StayPricer` turns a stay into nights** (check-in up to, not including, check-out) and asks
  the policy for each one. `BookingService` only asks for a stay's price.
- **Per night, not per stay,** because a season can change mid-stay (30 Nov to 3 Dec).
- **Why an interface with one class is not over-engineering:** YAGNI is about guessed needs.
  The manager has said seasonal pricing is coming, so this need is stated, not guessed.
- **Each night's rate is saved with the booking.** The price is what was agreed on the day,
  so new rates never change old bookings, and a retry replays the agreed price.
- **A change keeps what was agreed:** when PUT extends a stay, nights already booked keep
  their rate and only new nights get today's rate. Moving to another cabin reprices every
  night, since the old rates were for a different cabin.
- **Limit:** the seeded bookings predate pricing, so their `price` is `null`. No price is
  invented for them.
- **Limit:** a per-night policy cannot express stay-level deals such as "7 nights for the
  price of 6". Those would need a change to the interface.

## Improvement: availability calendar

Today a guest only learns a cabin is taken by trying to book it and getting a 409. This
endpoint shows the booked nights and each free night's price up front.

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/cabins/{cabinId}/availability?from=&to=` | Each night in the range: free or booked, and the rate if free |

```json
{
  "cabinId": 2,
  "nights": [
    { "date": "2026-12-19", "available": true, "rate": 900.00 },
    { "date": "2026-12-20", "available": false }
  ]
}
```

- **Fewer failed bookings:** the app or front desk shows a calendar, so guests pick dates
  that work and see the cost before committing.
- **Protects guest privacy:** today the only way to check is `GET /api/bookings?cabinId=`,
  which returns other guests' names and phone numbers. A booked night here says only
  `"available": false`.
- **Rates come from the `PricingPolicy`,** so seasonal rates appear with no extra work.
- **`to` is exclusive,** like check-out: `from=2026-12-19&to=2026-12-25` lists six nights, and
  a cabin's check-out day shows as free.
- **Codes:** 200, 404 for an unknown cabin, 400 if `to` is not after `from` or the range is
  over 90 nights. The cap keeps a single request small.
- **A missing or malformed date is a 400 in the usual `ApiError` shape,** with the parameter
  named in `fields`. These handlers are global, so the old endpoints also return `ApiError`
  for a bad parameter (for example `GET /api/bookings/abc`) instead of Spring's default body.
  The status code is unchanged.
- **A separate `AvailabilityService`** reads bookings and asks the `PricingPolicy` for free
  nights. It takes no lock: it only reads.
- **Trade-off:** it is a snapshot, so someone can book in between. The 409 stays as the real
  guarantee: the calendar only makes it rare.

## Missing or blank key

Spring throws `MissingRequestHeaderException` before the controller runs (found in the log
line `Resolved [...]`). The global handler maps it to a 400 in the usual `ApiError` shape,
with `fields: {"Idempotency-Key": "is required"}`. A blank key is a 400 from the service.
So is a key over 64 characters. A UUID is 36, so 64 leaves room for any sensible format while
stopping a client from storing an unbounded string as a map key.
