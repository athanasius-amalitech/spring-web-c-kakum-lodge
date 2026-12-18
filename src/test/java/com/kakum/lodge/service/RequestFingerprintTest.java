package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookCabinRequest;
import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

class RequestFingerprintTest {

    private static final Long CABIN_ID = 2L;
    private static final LocalDate CHECK_IN = LocalDate.of(2027, 2, 1);
    private static final LocalDate CHECK_OUT = LocalDate.of(2027, 2, 3);
    private static final BookCabinRequest REQUEST =
            new BookCabinRequest(CHECK_IN, CHECK_OUT, 2, "Ama Mensah", "0241112233");
    private static final String ORIGINAL = RequestFingerprint.of(CABIN_ID, REQUEST);

    @Test
    void sameDataGivesTheSameFingerprint() {
        BookCabinRequest copy =
                new BookCabinRequest(CHECK_IN, CHECK_OUT, 2, "Ama Mensah", "0241112233");

        assertThat(RequestFingerprint.of(CABIN_ID, copy)).isEqualTo(ORIGINAL);
    }

    @Test
    void anotherCabinChangesTheFingerprint() {
        assertThat(RequestFingerprint.of(3L, REQUEST)).isNotEqualTo(ORIGINAL);
    }

    @ParameterizedTest
    @MethodSource("requestsWithOneFieldChanged")
    void eachBodyFieldChangesTheFingerprint(BookCabinRequest changed) {
        assertThat(RequestFingerprint.of(CABIN_ID, changed)).isNotEqualTo(ORIGINAL);
    }

    static Stream<Arguments> requestsWithOneFieldChanged() {
        return Stream.of(
                argumentSet("checkIn", new BookCabinRequest(
                        CHECK_IN.plusDays(1), CHECK_OUT, 2, "Ama Mensah", "0241112233")),
                argumentSet("checkOut", new BookCabinRequest(
                        CHECK_IN, CHECK_OUT.plusDays(1), 2, "Ama Mensah", "0241112233")),
                argumentSet("guests", new BookCabinRequest(
                        CHECK_IN, CHECK_OUT, 3, "Ama Mensah", "0241112233")),
                argumentSet("guestName", new BookCabinRequest(
                        CHECK_IN, CHECK_OUT, 2, "Ama Mensa", "0241112233")),
                argumentSet("phone", new BookCabinRequest(
                        CHECK_IN, CHECK_OUT, 2, "Ama Mensah", "0241112234")));
    }
}
