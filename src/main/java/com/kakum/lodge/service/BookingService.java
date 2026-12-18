package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookCabinRequest;
import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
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

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final CabinRepository cabins;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final BookingEventRepository events;
    private final StayPricer pricer;
    private final Clock clock;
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

    public BookingResponse create(BookingRequest r) {
        synchronized (bookingLock) {
            return toResponse(insert(r));
        }
    }

    public BookingResponse book(Long cabinId, String idempotencyKey, BookCabinRequest r) {
        if (idempotencyKey.isBlank()) {
            throw new BadRequestException("Idempotency-Key must not be blank");
        }
        String fingerprint = RequestFingerprint.of(cabinId, r);

        synchronized (bookingLock) {
            Optional<IdempotencyRecord> previous = idempotencyKeys.find(idempotencyKey);
            if (previous.isPresent()) {
                return replay(previous.get(), fingerprint);
            }
            checkCapacity(cabinId, r.guests());
            Booking saved = insert(new BookingRequest(cabinId, r.checkIn(), r.checkOut(),
                    r.guests(), r.guestName(), r.phone()));
            idempotencyKeys.save(idempotencyKey, fingerprint, saved);
            return toResponse(saved);
        }
    }

    public BookingResponse update(Long id, BookingRequest r) {
        synchronized (bookingLock) {
            Booking existing = find(id);
            Cabin cabin = findCabin(r.cabinId());
            checkDates(r);
            checkBookingOverlap(id, r);
            List<NightlyRate> rates = pricer.price(cabin, r.checkIn(), r.checkOut(),
                    agreedRatesKeptBy(existing, r));
            Booking saved = bookings.save(new Booking(id, r.cabinId(), r.checkIn(), r.checkOut(),
                    r.guests(), r.guestName(), r.phone(), rates));
            record(BookingEventType.CHANGED, saved);
            return toResponse(saved);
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

    private Booking insert(BookingRequest r) {
        Cabin cabin = findCabin(r.cabinId());
        checkDates(r);
        checkBookingOverlap(null, r);
        List<NightlyRate> rates = pricer.price(cabin, r.checkIn(), r.checkOut(), List.of());
        Booking saved = bookings.save(new Booking(null, r.cabinId(), r.checkIn(), r.checkOut(),
                r.guests(), r.guestName(), r.phone(), rates));
        record(BookingEventType.CREATED, saved);
        return saved;
    }

    private static List<NightlyRate> agreedRatesKeptBy(Booking existing, BookingRequest r) {
        return existing.getCabinId().equals(r.cabinId()) ? existing.getRates() : List.of();
    }

    private void record(BookingEventType type, Booking snapshot) {
        events.append(new BookingEvent(type, clock.instant(), snapshot));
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

    private void checkDates(BookingRequest r) {
        if (!r.checkOut().isAfter(r.checkIn())) {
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

    private static BookingEventResponse toEventResponse(BookingEvent e) {
        return new BookingEventResponse(e.type(), e.occurredAt(), toResponse(e.snapshot()));
    }

    static BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone(), toPriceResponse(b));
    }

    private static PriceResponse toPriceResponse(Booking b) {
        if (!b.isPriced()) {
            return null;
        }
        List<PriceResponse.Night> nights = b.getRates().stream()
                .map(r -> new PriceResponse.Night(r.night(), r.rate()))
                .toList();
        return new PriceResponse(nights, b.total());
    }
}
