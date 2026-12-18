package com.kakum.lodge.dto;

import com.kakum.lodge.model.BookingEventType;
import java.time.Instant;

public record BookingEventResponse(
        BookingEventType type,
        Instant occurredAt,
        BookingResponse booking) {
}
