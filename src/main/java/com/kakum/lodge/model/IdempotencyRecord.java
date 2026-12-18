package com.kakum.lodge.model;

import java.time.Instant;

public record IdempotencyRecord(String fingerprint, Booking booking, Instant savedAt) {
}
