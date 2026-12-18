package com.kakum.lodge.repository;

import com.kakum.lodge.model.Booking;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyKeyRepositoryTest {

    private static final Booking BOOKING = new Booking(3L, 2L, LocalDate.of(2027, 2, 1),
            LocalDate.of(2027, 2, 3), 2, "Ama Mensah", "0241112233");

    private final MovableClock clock = new MovableClock(Instant.parse("2026-12-18T10:00:00Z"));
    private final IdempotencyKeyRepository keys = new IdempotencyKeyRepository(clock);

    @Test
    void keepsAKeyForTwentyFourHours() {
        keys.save("key-1", "fp", BOOKING);

        clock.advance(Duration.ofHours(24));

        assertThat(keys.find("key-1")).isPresent();
    }

    @Test
    void forgetsAKeyAfterTwentyFourHours() {
        keys.save("key-1", "fp", BOOKING);

        clock.advance(Duration.ofHours(24).plusSeconds(1));

        assertThat(keys.find("key-1")).isEmpty();
    }

    @Test
    void aDueSaveSweepsOutExpiredKeys() {
        keys.save("key-1", "fp", BOOKING);

        clock.advance(Duration.ofHours(25));
        keys.save("key-2", "fp", BOOKING);

        assertThat(keys.size()).isEqualTo(1);
    }

    @Test
    void aSaveBeforeTheNextSweepIsDueLeavesExpiredKeysInPlace() {
        keys.save("key-1", "fp", BOOKING);
        clock.advance(Duration.ofMinutes(30));
        keys.save("key-2", "fp", BOOKING);
        clock.advance(Duration.ofHours(24));
        keys.save("key-3", "fp", BOOKING);

        clock.advance(Duration.ofMinutes(1));
        keys.save("key-4", "fp", BOOKING);

        assertThat(keys.find("key-2")).isEmpty();
        assertThat(keys.size()).isEqualTo(3);
    }

    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
