package com.kakum.lodge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record BookingResponse(Long id, Long cabinId, LocalDate checkIn, LocalDate checkOut,
        int guests, String guestName, String phone,
        @Schema(description = "Null for bookings made before pricing existed")
        PriceResponse price) {
}
