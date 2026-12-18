package com.kakum.lodge;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Seeded: booking 1 in cabin 2 (sleeps 4) from 2026-12-20 to 2026-12-23. Cabin 1 sleeps 2.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CabinBookingApiTest {

    private static final String FREE_DATES = body("2027-02-01", "2027-02-03", 2);

    @Autowired
    private MockMvc mockMvc;

    private static String body(String checkIn, String checkOut, int guests) {
        return """
                {"checkIn":"%s","checkOut":"%s","guests":%d,
                 "guestName":"Ama Mensah","phone":"0241112233"}
                """.formatted(checkIn, checkOut, guests);
    }

    private ResultActions book(long cabinId, String key, String body) throws Exception {
        return mockMvc.perform(post("/api/cabins/{cabinId}/bookings", cabinId)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions bookingsInCabin(long cabinId) throws Exception {
        return mockMvc.perform(get("/api/bookings").param("cabinId", String.valueOf(cabinId)));
    }

    @Test
    void booksACabinAndPointsToTheNewBooking() throws Exception {
        book(2, "key-1", FREE_DATES)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.cabinId").value(2))
                .andExpect(jsonPath("$.checkIn").value("2027-02-01"));

        mockMvc.perform(get("/api/bookings/3")).andExpect(status().isOk());
    }

    @Test
    void aRetryReturnsTheOriginalBookingAndCreatesNoDuplicate() throws Exception {
        book(2, "key-1", FREE_DATES).andExpect(status().isCreated());

        book(2, "key-1", FREE_DATES)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(jsonPath("$.id").value(3));

        bookingsInCabin(2).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void aKeyReusedForDifferentDatesIsRejected() throws Exception {
        book(2, "key-1", FREE_DATES).andExpect(status().isCreated());

        book(2, "key-1", body("2027-03-01", "2027-03-03", 2))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.fields").isEmpty());

        bookingsInCabin(2).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void aKeyReusedForAnotherCabinIsRejected() throws Exception {
        book(2, "key-1", FREE_DATES).andExpect(status().isCreated());

        book(3, "key-1", FREE_DATES).andExpect(status().isUnprocessableContent());

        bookingsInCabin(3).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anOverlapIsRefusedAndDoesNotUseUpTheKey() throws Exception {
        book(2, "key-1", body("2026-12-21", "2026-12-24", 2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        book(2, "key-1", FREE_DATES).andExpect(status().isCreated());
    }

    @Test
    void aMissingKeyIsABadRequestInTheUsualErrorShape() throws Exception {
        mockMvc.perform(post("/api/cabins/2/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FREE_DATES))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());

        bookingsInCabin(2).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void aBlankKeyIsABadRequest() throws Exception {
        book(2, "  ", FREE_DATES).andExpect(status().isBadRequest());
    }

    @Test
    void aKeyOfSixtyFourCharactersIsAccepted() throws Exception {
        book(2, "k".repeat(64), FREE_DATES).andExpect(status().isCreated());
    }

    @Test
    void aKeyLongerThanSixtyFourCharactersIsABadRequest() throws Exception {
        book(2, "k".repeat(65), FREE_DATES)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Idempotency-Key must be at most 64 characters"));

        bookingsInCabin(2).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void aPhoneThatIsNotANumberIsABadRequest() throws Exception {
        book(2, "key-1", """
                {"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":2,
                 "guestName":"Ama Mensah","phone":"<script>alert(1)</script>"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phone")
                        .value("must be 7 to 20 digits or spaces, with an optional +"));
    }

    @Test
    void aPhoneWithACountryCodeAndSpacesIsAccepted() throws Exception {
        book(2, "key-1", """
                {"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":2,
                 "guestName":"Ama Mensah","phone":"+233 24 111 2233"}
                """)
                .andExpect(status().isCreated());
    }

    @Test
    void anUnknownCabinIsNotFound() throws Exception {
        book(99, "key-1", FREE_DATES).andExpect(status().isNotFound());
    }

    @Test
    void moreGuestsThanTheCabinSleepsIsABadRequest() throws Exception {
        book(1, "key-1", body("2027-02-01", "2027-02-03", 3))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cabin 1 sleeps 2, not 3"));
    }

    @Test
    void aCheckOutNotAfterCheckInIsABadRequest() throws Exception {
        book(2, "key-1", body("2027-02-03", "2027-02-03", 2)).andExpect(status().isBadRequest());
    }

    @Test
    void anInvalidBodyListsTheBadFields() throws Exception {
        book(2, "key-1", "{\"guests\":0,\"guestName\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkIn").exists())
                .andExpect(jsonPath("$.fields.guests").exists())
                .andExpect(jsonPath("$.fields.phone").exists());
    }

    @Test
    void simultaneousRetriesOfOneRequestCreateOneBooking() throws Exception {
        List<MockHttpServletResponse> responses = sendAtOnce(8, i -> "same-key");

        assertThat(responses).allSatisfy(r -> {
            assertThat(r.getStatus()).isEqualTo(201);
            assertThat(r.getHeader("Location")).endsWith("/api/bookings/3");
        });
        bookingsInCabin(2).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void simultaneousBookingsOfTheSameNightsLetOnlyOneThrough() throws Exception {
        List<MockHttpServletResponse> responses = sendAtOnce(8, i -> UUID.randomUUID().toString());

        assertThat(responses).filteredOn(r -> r.getStatus() == 201).hasSize(1);
        assertThat(responses).filteredOn(r -> r.getStatus() == 409).hasSize(7);
        bookingsInCabin(2).andExpect(jsonPath("$.length()").value(2));
    }

    private List<MockHttpServletResponse> sendAtOnce(int count,
            java.util.function.IntFunction<String> keyFor) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<MockHttpServletResponse>> calls = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String key = keyFor.apply(i);
            calls.add(() -> {
                start.await();
                return book(2, key, FREE_DATES).andReturn().getResponse();
            });
        }
        try (ExecutorService pool = Executors.newFixedThreadPool(count)) {
            List<Future<MockHttpServletResponse>> futures =
                    calls.stream().map(pool::submit).toList();
            start.countDown();
            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (Future<MockHttpServletResponse> f : futures) {
                responses.add(f.get());
            }
            return responses;
        }
    }
}
