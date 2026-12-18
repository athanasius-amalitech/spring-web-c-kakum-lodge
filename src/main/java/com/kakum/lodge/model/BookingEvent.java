package com.kakum.lodge.model;

import java.time.Instant;

public record BookingEvent(BookingEventType type, Instant occurredAt, Booking snapshot) {
}
