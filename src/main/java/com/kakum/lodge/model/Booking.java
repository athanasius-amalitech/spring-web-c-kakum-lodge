package com.kakum.lodge.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class Booking {
    private final Long id;
    private final Long cabinId;
    private final LocalDate checkIn;
    private final LocalDate checkOut;
    private final int guests;
    private final String guestName;
    private final String phone;
    private final List<NightlyRate> rates;

    public Booking(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
            int guests, String guestName, String phone) {
        this(id, cabinId, checkIn, checkOut, guests, guestName, phone, List.of());
    }

    public Booking(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
            int guests, String guestName, String phone, List<NightlyRate> rates) {
        this.id = id;
        this.cabinId = cabinId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.guests = guests;
        this.guestName = guestName;
        this.phone = phone;
        this.rates = List.copyOf(rates);
    }

    public boolean isPriced() {
        return !rates.isEmpty();
    }

    public BigDecimal total() {
        return rates.stream().map(NightlyRate::rate).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Long getId() {
        return id;
    }

    public Long getCabinId() {
        return cabinId;
    }

    public LocalDate getCheckIn() {
        return checkIn;
    }

    public LocalDate getCheckOut() {
        return checkOut;
    }

    public int getGuests() {
        return guests;
    }

    public String getGuestName() {
        return guestName;
    }

    public String getPhone() {
        return phone;
    }

    public List<NightlyRate> getRates() {
        return rates;
    }
}
