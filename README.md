# Kakum Lodge: Cabins API

The lodge can now take a booking safely over a bad connection. A retried request never
creates a second booking, overlapping dates get a clear 409, and every booking keeps a
history that survives cancellation. Prices are stored night by night, so seasonal pricing
can be added later without touching booking code.

All endpoints the front desk used before still work, and the 14 original tests still pass.

## Documents

| Document | What it covers |
| --- | --- |
| [API design note](docs/API-DESIGN.md) | Resource model, URIs, verbs, status codes and the exact retry behaviour |
| [Design rationale](docs/DESIGN-RATIONALE.md) | Why each choice was made, and how the design takes on seasonal pricing |
| [Test note](docs/TEST-NOTE.md) | What the tests cover and what they do not |
| OpenAPI spec | Served live at `/v3/api-docs`, with Swagger UI at `/swagger-ui.html` |

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs all 108 tests
```

Data is kept in memory, so a restart resets it to the seeded cabins and bookings.

## New endpoints

| Method | Path | What it does |
| --- | --- | --- |
| POST | `/api/cabins/{cabinId}/bookings` | Book a cabin. Needs an `Idempotency-Key` header, so a retry is safe |
| GET | `/api/bookings/{id}/history` | Every event for a booking, even after it is cancelled |
| GET | `/api/cabins/{cabinId}/availability?from=&to=` | Free and booked nights, with the rate of each free night |
| PATCH | `/api/bookings/{id}` | Change only some fields of a booking, such as the dates |

### Book a cabin

```http
POST /api/cabins/2/bookings
Idempotency-Key: 6f1c2a9e-4b7d-4e0a-9c3f-2d8b1a7e5c40
Content-Type: application/json

{"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":2,
 "guestName":"Ama Mensah","phone":"0241112233"}
```

The app makes one key per booking attempt and sends the same key on every retry.

| Result | When |
| --- | --- |
| 201 with `Location: /api/bookings/{id}` | Booked. A retry with the same key and body gets the same 201 back |
| 400 | Missing, blank or over-long key, invalid field, check-out not after check-in, or too many guests |
| 404 | Unknown cabin |
| 409 | The dates overlap another booking. The key is not used up |
| 422 | The key was already used for a different request |

## Existing endpoints

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/cabins` | List the cabins |
| GET | `/api/cabins/{id}` | Fetch one cabin |
| POST | `/api/cabins` | Add a cabin |
| PUT | `/api/cabins/{id}` | Change a cabin |
| DELETE | `/api/cabins/{id}` | Remove a cabin |
| GET | `/api/bookings` | List bookings (optional `?cabinId=`) |
| GET | `/api/bookings/{id}` | Fetch one booking |
| POST | `/api/bookings` | Make a booking |
| PUT | `/api/bookings/{id}` | Change a booking |
| DELETE | `/api/bookings/{id}` | Cancel a booking |

Their paths, request bodies and success codes are unchanged. Five things changed on purpose,
and each is explained in the [design rationale](docs/DESIGN-RATIONALE.md#changes-to-existing-endpoints):

1. POST and PUT on bookings now refuse overlapping dates with a 409.
2. Booking responses gain a `price` field.
3. A missing or malformed parameter, or a malformed JSON body, now returns the usual
   `ApiError` body.
4. Every change to a booking is now recorded in its history.
5. An unexpected error now returns a 500 in the usual `ApiError` body and is logged.

## Code layout

The code keeps the starter's layers. Controllers handle HTTP only. Every business rule, such
as overlap, retry safety, pricing and history, lives in the service layer.

| Package | Holds |
| --- | --- |
| `controller` | HTTP endpoints and OpenAPI annotations |
| `service` | Business rules: `BookingService`, `AvailabilityService`, `StayPricer`, `PricingPolicy` |
| `repository` | In-memory stores for cabins, bookings, idempotency keys and booking events |
| `model` | Domain objects. They never leave the service layer |
| `dto` | Request and response records, with Bean Validation |
| `web` | `GlobalExceptionHandler`, which gives every error the same `ApiError` body |
| `config` | The clock and the OpenAPI setup |
