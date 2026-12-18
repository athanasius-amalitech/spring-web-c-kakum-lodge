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
    static final Duration SWEEP_INTERVAL = Duration.ofHours(1);

    private final Map<String, IdempotencyRecord> store = new ConcurrentHashMap<>();
    private final Clock clock;
    private volatile Instant nextSweep;

    public IdempotencyKeyRepository(Clock clock) {
        this.clock = clock;
        this.nextSweep = clock.instant();
    }

    public Optional<IdempotencyRecord> find(String key) {
        return Optional.ofNullable(store.get(key)).filter(entry -> !isExpired(entry));
    }

    public void save(String key, String fingerprint, Booking booking) {
        sweepExpiredKeysIfDue();
        store.put(key, new IdempotencyRecord(fingerprint, booking, clock.instant()));
    }

    int size() {
        return store.size();
    }

    // find() already ignores expired keys. The sweep only frees memory, so once an hour is enough.
    private void sweepExpiredKeysIfDue() {
        Instant now = clock.instant();
        if (now.isBefore(nextSweep)) {
            return;
        }
        nextSweep = now.plus(SWEEP_INTERVAL);
        store.values().removeIf(this::isExpired);
    }

    private boolean isExpired(IdempotencyRecord entry) {
        return entry.savedAt().plus(RETENTION).isBefore(clock.instant());
    }
}
