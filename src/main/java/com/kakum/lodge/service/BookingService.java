package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookCabinRequest;
import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.BookingOverlapException;
import com.kakum.lodge.exception.IdempotencyKeyReusedException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.IdempotencyRecord;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import com.kakum.lodge.repository.IdempotencyKeyRepository;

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
    private final Object bookingLock = new Object();

    public BookingService(BookingRepository bookings, CabinRepository cabins,
            IdempotencyKeyRepository idempotencyKeys) {
        this.bookings = bookings;
        this.cabins = cabins;
        this.idempotencyKeys = idempotencyKeys;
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
            find(id);
            checkRequest(r);
            checkBookingOverlap(id, r);
            Booking saved = bookings.save(new Booking(id, r.cabinId(), r.checkIn(), r.checkOut(),
                    r.guests(), r.guestName(), r.phone()));
            return toResponse(saved);
        }
    }

    public void delete(Long id) {
        find(id);
        bookings.deleteById(id);
    }

    private Booking insert(BookingRequest r) {
        checkRequest(r);
        checkBookingOverlap(null, r);
        return bookings.save(new Booking(null, r.cabinId(), r.checkIn(), r.checkOut(),
                r.guests(), r.guestName(), r.phone()));
    }

    private BookingResponse replay(IdempotencyRecord previous, String fingerprint) {
        if (!previous.fingerprint().equals(fingerprint)) {
            throw new IdempotencyKeyReusedException(
                    "Idempotency-Key was already used for a different booking request");
        }
        return toResponse(previous.booking());
    }

    private void checkCapacity(Long cabinId, int guests) {
        Cabin cabin = cabins.findById(cabinId)
                .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
        if (guests > cabin.getSleeps()) {
            throw new BadRequestException("Cabin " + cabinId + " sleeps " + cabin.getSleeps()
                    + ", not " + guests);
        }
    }

    private void checkRequest(BookingRequest r) {
        if (!cabins.existsById(r.cabinId())) {
            throw new NotFoundException("Cabin " + r.cabinId() + " not found");
        }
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

    static BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone());
    }
}
