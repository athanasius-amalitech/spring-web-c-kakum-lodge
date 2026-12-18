package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookCabinRequest;
import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.dto.PatchBookingRequest;
import com.kakum.lodge.dto.PriceResponse;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.BookingOverlapException;
import com.kakum.lodge.exception.IdempotencyKeyReusedException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.model.BookingEventType;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.IdempotencyRecord;
import com.kakum.lodge.model.NightlyRate;
import com.kakum.lodge.repository.BookingEventRepository;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import com.kakum.lodge.repository.IdempotencyKeyRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;

import static java.util.Objects.requireNonNullElse;

@Service
public class BookingService {

    static final int MAX_IDEMPOTENCY_KEY_LENGTH = 64;

    private final BookingRepository bookings;
    private final CabinRepository cabins;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final BookingEventRepository events;
    private final StayPricer pricer;
    private final Clock clock;
    // Every write runs under this one lock. A booking is only safe if the key check, the overlap
    // check and the save happen as one step. Making each store atomic on its own is not enough,
    // because the overlap check reads many bookings before one is saved.
    private final Object bookingLock = new Object();

    public BookingService(BookingRepository bookings, CabinRepository cabins,
            IdempotencyKeyRepository idempotencyKeys, BookingEventRepository events,
            StayPricer pricer, Clock clock) {
        this.bookings = bookings;
        this.cabins = cabins;
        this.idempotencyKeys = idempotencyKeys;
        this.events = events;
        this.pricer = pricer;
        this.clock = clock;
    }

    public List<BookingResponse> list(Long cabinId) {
        List<Booking> found = cabinId == null ? bookings.findAll()
                : bookings.findByCabinId(cabinId);
        return found.stream().map(BookingService::toResponse).toList();
    }

    public BookingResponse get(Long id) {
        return toResponse(find(id));
    }

    public BookingResponse create(BookingRequest request) {
        synchronized (bookingLock) {
            return toResponse(insert(request));
        }
    }

    public BookingResponse book(Long cabinId, String idempotencyKey, BookCabinRequest request) {
        checkIdempotencyKey(idempotencyKey);
        String fingerprint = RequestFingerprint.of(cabinId, request);

        synchronized (bookingLock) {
            Optional<IdempotencyRecord> previous = idempotencyKeys.find(idempotencyKey);
            if (previous.isPresent()) {
                return replay(previous.get(), fingerprint);
            }
            checkCapacity(cabinId, request.guests());
            Booking saved = insert(new BookingRequest(cabinId, request.checkIn(),
                    request.checkOut(), request.guests(), request.guestName(), request.phone()));
            idempotencyKeys.save(idempotencyKey, fingerprint, saved);
            return toResponse(saved);
        }
    }

    public BookingResponse update(Long id, BookingRequest request) {
        synchronized (bookingLock) {
            return toResponse(change(find(id), request));
        }
    }

    public BookingResponse patch(Long id, PatchBookingRequest patch) {
        synchronized (bookingLock) {
            Booking existing = find(id);
            return toResponse(change(existing, merge(existing, patch)));
        }
    }

    public void delete(Long id) {
        synchronized (bookingLock) {
            Booking cancelled = find(id);
            bookings.deleteById(id);
            record(BookingEventType.CANCELLED, cancelled);
        }
    }

    public List<BookingEventResponse> history(Long id) {
        List<BookingEvent> found = events.findByBookingId(id);
        if (found.isEmpty() && bookings.findById(id).isEmpty()) {
            throw new NotFoundException("Booking " + id + " not found");
        }
        return found.stream().map(BookingService::toEventResponse).toList();
    }

    private Booking insert(BookingRequest request) {
        Cabin cabin = findCabin(request.cabinId());
        checkDates(request);
        checkBookingOverlap(null, request);
        List<NightlyRate> rates = pricer.price(cabin, request.checkIn(), request.checkOut(),
                List.of());
        Booking saved = bookings.save(new Booking(null, request.cabinId(), request.checkIn(),
                request.checkOut(), request.guests(), request.guestName(), request.phone(), rates));
        record(BookingEventType.CREATED, saved);
        return saved;
    }

    private Booking change(Booking existing, BookingRequest request) {
        Cabin cabin = findCabin(request.cabinId());
        checkDates(request);
        checkBookingOverlap(existing.getId(), request);
        List<NightlyRate> rates = pricer.price(cabin, request.checkIn(), request.checkOut(),
                agreedRatesKeptBy(existing, request));
        Booking saved = bookings.save(new Booking(existing.getId(), request.cabinId(),
                request.checkIn(), request.checkOut(), request.guests(), request.guestName(),
                request.phone(), rates));
        record(BookingEventType.CHANGED, saved);
        return saved;
    }

    private static BookingRequest merge(Booking existing, PatchBookingRequest patch) {
        return new BookingRequest(
                requireNonNullElse(patch.cabinId(), existing.getCabinId()),
                requireNonNullElse(patch.checkIn(), existing.getCheckIn()),
                requireNonNullElse(patch.checkOut(), existing.getCheckOut()),
                requireNonNullElse(patch.guests(), existing.getGuests()),
                requireNonNullElse(patch.guestName(), existing.getGuestName()),
                requireNonNullElse(patch.phone(), existing.getPhone()));
    }

    private static List<NightlyRate> agreedRatesKeptBy(Booking existing, BookingRequest request) {
        return existing.getCabinId().equals(request.cabinId()) ? existing.getRates() : List.of();
    }

    private void record(BookingEventType type, Booking snapshot) {
        events.append(new BookingEvent(type, clock.instant(), snapshot));
    }

    private static void checkIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey.isBlank()) {
            throw new BadRequestException("Idempotency-Key must not be blank");
        }
        if (idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BadRequestException("Idempotency-Key must be at most "
                    + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
    }

    private BookingResponse replay(IdempotencyRecord previous, String fingerprint) {
        if (!previous.fingerprint().equals(fingerprint)) {
            throw new IdempotencyKeyReusedException(
                    "Idempotency-Key was already used for a different booking request");
        }
        return toResponse(previous.booking());
    }

    private void checkCapacity(Long cabinId, int guests) {
        Cabin cabin = findCabin(cabinId);
        if (guests > cabin.getSleeps()) {
            throw new BadRequestException("Cabin " + cabinId + " sleeps " + cabin.getSleeps()
                    + ", not " + guests);
        }
    }

    private Cabin findCabin(Long cabinId) {
        return cabins.findById(cabinId)
                .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
    }

    private void checkDates(BookingRequest request) {
        if (!request.checkOut().isAfter(request.checkIn())) {
            throw new BadRequestException("Check-out must be after check-in");
        }
    }

    private boolean isDateOverlap(LocalDate existingCheckIn,
            LocalDate existingCheckOut, LocalDate newCheckIn, LocalDate newCheckOut) {
        return existingCheckIn.isBefore(newCheckOut) && newCheckIn.isBefore(existingCheckOut);
    }

    private void checkBookingOverlap(Long bookingId, BookingRequest request) {
        List<Booking> cabinBookings = bookings.findByCabinId(request.cabinId());

        boolean clashes = cabinBookings.stream()
                .filter(b -> !Objects.equals(b.getId(), bookingId))
                .anyMatch(b -> isDateOverlap(b.getCheckIn(), b.getCheckOut(),
                        request.checkIn(), request.checkOut()));

        if (clashes) {
            throw new BookingOverlapException("Cabin " + request.cabinId()
                    + " is already booked for some nights between " + request.checkIn()
                    + " and " + request.checkOut() + ". Choose other dates.");
        }
    }

    private Booking find(Long id) {
        return bookings.findById(id)
                .orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
    }

    private static BookingEventResponse toEventResponse(BookingEvent event) {
        return new BookingEventResponse(event.type(), event.occurredAt(),
                toResponse(event.snapshot()));
    }

    static BookingResponse toResponse(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getCabinId(), booking.getCheckIn(),
                booking.getCheckOut(), booking.getGuests(), booking.getGuestName(),
                booking.getPhone(), toPriceResponse(booking));
    }

    private static PriceResponse toPriceResponse(Booking booking) {
        if (!booking.isPriced()) {
            return null;
        }
        List<PriceResponse.Night> nights = booking.getRates().stream()
                .map(rate -> new PriceResponse.Night(rate.night(), rate.rate()))
                .toList();
        return new PriceResponse(nights, booking.total());
    }
}
