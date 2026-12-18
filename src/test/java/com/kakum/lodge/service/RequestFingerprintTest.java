package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookCabinRequest;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RequestFingerprintTest {

    private static final BookCabinRequest REQUEST = new BookCabinRequest(
            LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 2, "Ama Mensah", "0241112233");

    @Test
    void sameDataGivesTheSameFingerprint() {
        BookCabinRequest copy = new BookCabinRequest(
                LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 2, "Ama Mensah", "0241112233");

        assertThat(RequestFingerprint.of(2L, copy)).isEqualTo(RequestFingerprint.of(2L, REQUEST));
    }

    @Test
    void everyFieldChangesTheFingerprint() {
        String original = RequestFingerprint.of(2L, REQUEST);

        assertThat(RequestFingerprint.of(3L, REQUEST)).isNotEqualTo(original);
        assertThat(RequestFingerprint.of(2L, with(LocalDate.of(2027, 2, 2), REQUEST.checkOut(), 2, "Ama Mensah", "0241112233"))).isNotEqualTo(original);
        assertThat(RequestFingerprint.of(2L, with(REQUEST.checkIn(), LocalDate.of(2027, 2, 4), 2, "Ama Mensah", "0241112233"))).isNotEqualTo(original);
        assertThat(RequestFingerprint.of(2L, with(REQUEST.checkIn(), REQUEST.checkOut(), 3, "Ama Mensah", "0241112233"))).isNotEqualTo(original);
        assertThat(RequestFingerprint.of(2L, with(REQUEST.checkIn(), REQUEST.checkOut(), 2, "Ama Mensa", "0241112233"))).isNotEqualTo(original);
        assertThat(RequestFingerprint.of(2L, with(REQUEST.checkIn(), REQUEST.checkOut(), 2, "Ama Mensah", "0241112234"))).isNotEqualTo(original);
    }

    private static BookCabinRequest with(LocalDate in, LocalDate out, int guests, String name, String phone) {
        return new BookCabinRequest(in, out, guests, name, phone);
    }
}
