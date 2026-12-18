# Test note

There are 108 tests and all of them pass. The 14 original tests are unchanged and still pass.
Run them with `mvn test`.

Most tests call the API through MockMvc, so each one checks a status code and a body the way
a client would see them. Every API test that changes data rebuilds the app between tests,
so each one starts from the seeded data and no test depends on another.

## What is covered

| Area | Test class | Tests | What they prove |
| --- | --- | --- | --- |
| Original contract | `BookingApiTest`, `CabinApiTest` | 14 | The front desk's endpoints behave as before |
| Overlap rule | `BookingOverlapTest` | 10 | All five ways two stays can clash give a 409, back-to-back stays are allowed, and an update does not clash with itself |
| Retry-safe booking | `CabinBookingApiTest` | 17 | Happy path, every error path including the key length and phone format, and the retry tests below |
| Fingerprint | `RequestFingerprintTest` | 7 | The same data gives the same hash, and each field changes it, one test per field |
| Key expiry | `IdempotencyKeyRepositoryTest` | 4 | A key is kept for 24 hours and forgotten after, and expired keys are swept at most once an hour |
| History | `BookingHistoryApiTest` | 8 | Each action records the right event, history survives cancellation, and a refused request or a retry records nothing |
| Partial updates | `BookingPatchApiTest` | 14 | Only the fields sent change, null and empty patches keep values, and PATCH follows the same date, overlap, pricing and history rules as PUT |
| Pricing | `PricingApiTest`, `StayPricerTest` | 10 | Per-night prices, agreed rates kept after a rate change, and repricing on a cabin move |
| Seasonal pricing | `SeasonalPricingApiTest` | 2 | A new `PricingPolicy` changes prices with no booking code changed |
| Availability calendar | `AvailabilityApiTest` | 11 | Booked and free nights, no guest details, the 90-night limit, and every error path |
| Malformed bodies | `MalformedBodyApiTest` | 3 | A wrong type or an impossible date names the field, and broken JSON gets the usual `ApiError` body |
| Unexpected errors | `UnexpectedErrorApiTest` | 2 | An unexpected error is a 500 in the usual `ApiError` body without its internal message, and Spring's own errors keep their status |
| OpenAPI spec | `OpenApiSpecTest` | 6 | The spec lists every outcome of the retry-safe booking, documents PATCH, and every error uses `ApiError` |

### The retry-safety tests

These prove a repeated request does not create a duplicate:

1. `aRetryReturnsTheOriginalBookingAndCreatesNoDuplicate`: the same key twice gives the same
   201 and the same id, and the cabin still has only one new booking.
2. `anOverlapIsRefusedAndDoesNotUseUpTheKey`: after a 409, the same key works with free dates.
3. `aKeyReusedForDifferentDatesIsRejected` and `aKeyReusedForAnotherCabinIsRejected`: a key
   reused for a different request gets a 422 and saves nothing.
4. `simultaneousRetriesOfOneRequestCreateOneBooking`: eight copies of one request at the same
   moment create one booking.
5. `simultaneousBookingsOfTheSameNightsLetOnlyOneThrough`: eight different requests for the
   same nights give one 201 and seven 409s.
6. `aRetryAfterARateChangeReturnsTheAgreedPrice`: a retry replays the original price.

To check that tests 4 and 5 can fail, the lock was removed and they were run three times.
They failed every time.

## What is not covered

- **The concurrency tests rely on chance.** They make a race very likely but cannot prove
  there is none.
- **Key expiry over HTTP.** Expiry is tested on the key store with a controlled clock, not
  through the API.
- **Retries of PUT, PATCH and DELETE.** These have no idempotency key. A retried PUT or PATCH
  leaves the same booking but adds a second `CHANGED` event to its history. A retried DELETE
  gets a 404.
