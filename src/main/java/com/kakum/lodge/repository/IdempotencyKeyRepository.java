package com.kakum.lodge.repository;

import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.IdempotencyRecord;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

@Repository
public class IdempotencyKeyRepository {

    public static final Duration RETENTION = Duration.ofHours(24);

    private final Map<String, IdempotencyRecord> store = new ConcurrentHashMap<>();
    private final Clock clock;

    public IdempotencyKeyRepository(Clock clock) {
        this.clock = clock;
    }

    public Optional<IdempotencyRecord> find(String key) {
        return Optional.ofNullable(store.get(key)).filter(r -> !isExpired(r));
    }

    public void save(String key, String fingerprint, Booking booking) {
        store.values().removeIf(this::isExpired);
        store.put(key, new IdempotencyRecord(fingerprint, booking, clock.instant()));
    }

    private boolean isExpired(IdempotencyRecord r) {
        return r.savedAt().plus(RETENTION).isBefore(clock.instant());
    }
}
