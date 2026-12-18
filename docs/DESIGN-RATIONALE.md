# Design rationale

This note explains why the booking feature is built the way it is. The short version: the
client names each booking attempt with a key, the server remembers keys that worked, and
one lock in the service makes the check and the save happen as one step. Prices are worked
out per night by a replaceable policy, so seasonal pricing is a new class and nothing more.

For the full contract, see the [API design note](API-DESIGN.md).

## 1. Keeping the create action safe under retry

### The problem

A guest's app sends a booking. The server saves it, but the reply is lost. The app sends the
same request again. Before this change, the server saved a second booking.

### Options considered

| Option | Why it was not enough |
| --- | --- |
| Treat an identical body as a duplicate | Two retries and two real bookings look the same. The server cannot tell them apart |
| Rely on the overlap check | A retry clashes with its own booking and gets a 409. The app then tells a guest who is booked that the cabin is taken |
| **Client-made idempotency key** | **Chosen.** Only the client knows it is retrying, so the client names the attempt |

### How it works

The server keeps `key → (fingerprint, booking, savedAt)` for each key that produced a
booking. A request then goes through these steps inside one lock:

1. **Key seen, same fingerprint:** return the original 201. Nothing new is saved.
2. **Key seen, different fingerprint:** return 422. This is a bug in the app.
3. **Key not seen:** check the cabin, the guest count and the dates, then save the booking
   and the key together.

Each step is there for a reason:

- **The key is checked first.** Otherwise a retry would reach the overlap check and get a 409
  for its own booking.
- **Only a success saves its key.** If a 409 saved the key, the guest's next try with new
  dates would get a 422 and be stuck.
- **The fingerprint is a SHA-256 hash** of the cabin id and every body field, joined in a
  fixed order. It hashes the parsed request, so a retry with fields in another order still
  matches. It lists the fields by name and does not use `toString()`, so a later change to
  logging cannot drop a field from the check without anyone noticing.
- **The stored booking is replayed,** so a retry gets the original answer even if the
  booking or the cabin's rate changed in between.
- **One lock covers check and save.** `ConcurrentHashMap` makes each read and write safe on
  its own. It does not protect the gap between "check" and "save". Without the lock, two
  requests at the same moment could both see free dates. A test sends eight requests at once
  and fails when the lock is removed. An atomic `putIfAbsent` on the key store would not be
  enough: the overlap check reads many bookings before one is saved, so the whole step needs
  the lock.
- **Keys are at most 64 characters.** A UUID fits with room to spare, and a client cannot
  fill memory with very long keys.
- **Keys are kept for 24 hours.** The window is set by how long a client might retry. After
  it, a late retry is treated as new. Its own booking still holds the dates, so it gets a
  409. The answer can mislead, but a second booking is still impossible.

### Limits

- The lock and the key store live in one process. Running several servers would need a
  shared database with a unique constraint on the key. The data is in memory anyway, so the
  app runs as one instance today.
- A `|` inside a name could in theory make two requests hash alike. Prefixing each field with
  its length would remove this. It was accepted as very unlikely for a lodge.

## 2. Status codes

| Code | Used for | Why this code |
| --- | --- | --- |
| 201 | A booking was made, or a retry of one | A new resource exists. `Location` points to where it can be fetched, `/api/bookings/{id}`, not where it was created |
| 200 | Reads, history, the calendar, PUT and PATCH | Nothing new was created |
| 204 | DELETE | Done, with nothing to return |
| 400 | Missing or over-long key, invalid field, bad dates, too many guests | The request itself is wrong. `fields` names the bad field where there is one |
| 404 | Unknown cabin or booking | The resource in the path does not exist |
| 409 | The dates overlap another booking | The request is valid but clashes with the current state. The guest can fix it by picking other dates |
| 422 | Key reused for a different request | The body is valid, so it is not a 400. A 409 would wrongly say "pick other dates". The IETF draft for the `Idempotency-Key` header also uses 422 |

Every error uses the same `ApiError` body. A client needs only one error parser. Each handled
error is logged, so a disputed booking or a 409 can be traced in the logs. An unexpected
error is logged with its stack trace and returns a 500 in the same body, without the
internal message.

## 3. Taking on seasonal pricing without a rewrite

The manager said seasonal pricing is coming. The design takes it on in three ways.

1. **A `PricingPolicy` interface prices one night:** `rateFor(cabin, night)`. Today
   `FlatRatePricingPolicy` returns the cabin's rate. Seasonal pricing is a new class. No
   booking code changes.
2. **Per night, not per stay,** because a season can change mid-stay. A stay from 30 November
   to 2 December is priced at two different rates.
3. **Each night's rate is stored with the booking.** The price is what was agreed on the day.
   A later rate change never alters an existing booking or a replayed retry. When a stay is
   extended, the old nights keep their rate and only the new nights get today's rate.

`SeasonalPricingApiTest` proves the first point. It swaps in a December peak policy and checks
that a booking and the calendar both show the new rates.

**Why an interface with one class is not over-engineering:** YAGNI warns against building for
needs you guess at. This need was stated by the business.

**Limit:** a per-night policy cannot express a stay-level deal such as "7 nights for the price
of 6". That would need a change to the interface.

## 4. Partial updates

PUT replaces the whole booking, so a guest moving their dates had to resend every field.
`PATCH /api/bookings/{id}` takes only the fields that change.

- **JSON merge patch (RFC 7396)** was chosen over JSON Patch (RFC 6902). A merge patch is a
  plain object such as `{"checkOut":"2027-02-04"}`. It is easy for any client to build. JSON
  Patch is a list of operations, which this booking does not need.
- **Merge first, then validate the result.** A patch that sends only `checkOut` is checked
  against the booking's current `checkIn`.
- **PUT and PATCH share one method in the service,** so the overlap check, pricing and history
  apply to both in the same way.

## 5. Booking history

The manager wants a disputed stay to be rebuilt at any time. Each change to a booking adds a
`CREATED`, `CHANGED` or `CANCELLED` event to a separate log that is only ever added to. Each
event holds a timestamp and a full copy of the booking, price included. A dispute is settled
by reading the events, with no replaying.

The log has no update or delete method, so nothing can remove history. Events are written
inside the booking lock, so their order is the order the changes happened.

## 6. Improvement: availability calendar

`GET /api/cabins/{cabinId}/availability?from=&to=` lists each night as free or booked, with
the rate of each free night.

It helps the business and its clients in three ways:

1. **Fewer failed bookings.** Today a guest learns a cabin is taken only by trying to book it
   and getting a 409. The calendar lets the app show free dates and the cost up front.
2. **Guest privacy.** Before this, the only way to check was `GET /api/bookings?cabinId=`,
   which returns other guests' names and phone numbers. A booked night here shows only
   `"available": false`. A test checks that no guest details appear.
3. **Seasonal rates come for free.** The calendar asks the same `PricingPolicy`, so it shows
   seasonal rates the day they exist.

**Trade-off:** the calendar is a snapshot. Someone can book a night after it is shown. The
409 stays as the real guarantee. The calendar only makes it rare.

## Changes to existing endpoints

The brief asks that existing endpoints keep working. Five changes were made on purpose. None
changes a path, a request body or a success code, and the 14 original tests still pass.

1. **POST and PUT on `/api/bookings` refuse overlapping dates with a 409.** Double booking was
   never valid behaviour, and it is the bug the manager wants fixed. Leaving it open on the
   front desk's endpoints would leave the bug in place. The 409 uses the same `ApiError` body
   the front desk already reads for 400 and 404.
2. **Booking responses gain a `price` field.** Adding a field does not break a client that
   ignores fields it does not know. Bookings made before pricing existed show `"price": null`.
3. **A missing or malformed parameter, or a malformed JSON body, returns the usual `ApiError`
   body.** Before, Spring's own body was returned. The status code is still 400. Where the bad
   field is known, `fields` names it. This makes errors consistent and gives the field-level
   detail the brief asks for.
4. **POST, PUT and DELETE now write to the booking history.** Their responses do not change.
5. **An unexpected error returns a 500 in the usual `ApiError` body.** Before, Spring's own
   body was returned. Spring's own errors, such as a 405, keep their status and headers.
