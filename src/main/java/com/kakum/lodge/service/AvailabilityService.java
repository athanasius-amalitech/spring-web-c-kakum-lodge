package com.kakum.lodge.service;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AvailabilityService {

    static final int MAX_NIGHTS = 90;

    private final CabinRepository cabins;
    private final BookingRepository bookings;
    private final PricingPolicy pricing;

    public AvailabilityService(CabinRepository cabins, BookingRepository bookings,
            PricingPolicy pricing) {
        this.cabins = cabins;
        this.bookings = bookings;
        this.pricing = pricing;
    }

    /**
     * Lists each night from {@code from} up to (not including) {@code to}, like check-in and
     * check-out. A booked night carries no rate and nothing about the guest who booked it.
     */
    public AvailabilityResponse availability(Long cabinId, LocalDate from, LocalDate to) {
        Cabin cabin = cabins.findById(cabinId)
                .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
        checkRange(from, to);
        List<Booking> cabinBookings = bookings.findByCabinId(cabinId);
        List<AvailabilityResponse.Night> nights = from.datesUntil(to)
                .map(night -> isBooked(night, cabinBookings)
                        ? AvailabilityResponse.Night.booked(night)
                        : AvailabilityResponse.Night.free(night, pricing.rateFor(cabin, night)))
                .toList();
        return new AvailabilityResponse(cabinId, nights);
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (!to.isAfter(from)) {
            throw new BadRequestException("'to' must be after 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_NIGHTS) {
            throw new BadRequestException("A range can cover at most " + MAX_NIGHTS + " nights");
        }
    }

    private static boolean isBooked(LocalDate night, List<Booking> cabinBookings) {
        return cabinBookings.stream().anyMatch(b ->
                !night.isBefore(b.getCheckIn()) && night.isBefore(b.getCheckOut()));
    }
}
