package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Seeded: booking 1 (cabin 2, 20-23 Dec 2026) and booking 2 (cabin 1, 27-29 Dec 2026).
// A booking made in a test gets id 3.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingHistoryApiTest {

    private static final String NEW_BOOKING = """
            {"cabinId":3,"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":2,
             "guestName":"Nana Asante","phone":"0277001122"}
            """;
    private static final String CHANGED_BOOKING = NEW_BOOKING.replace("2027-01-11", "2027-01-12");
    private static final String CABIN_BOOKING = """
            {"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":2,
             "guestName":"Nana Asante","phone":"0277001122"}
            """;

    @Autowired
    private MockMvc mockMvc;

    private ResultActions history(long bookingId) throws Exception {
        return mockMvc.perform(get("/api/bookings/{id}/history", bookingId));
    }

    private void createBooking() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                .content(NEW_BOOKING)).andExpect(status().isCreated());
    }

    private ResultActions bookCabin(String key) throws Exception {
        return mockMvc.perform(post("/api/cabins/3/bookings").header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(CABIN_BOOKING));
    }

    @Test
    void theOldPostRecordsACreatedEvent() throws Exception {
        createBooking();

        history(3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].occurredAt").exists())
                .andExpect(jsonPath("$[0].booking.checkOut").value("2027-01-11"));
    }

    @Test
    void theNewEndpointRecordsACreatedEvent() throws Exception {
        bookCabin("key-1").andExpect(status().isCreated());

        history(3)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("CREATED"));
    }

    @Test
    void aRetryRecordsNoSecondEvent() throws Exception {
        bookCabin("key-1").andExpect(status().isCreated());
        bookCabin("key-1").andExpect(status().isCreated());

        history(3).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void aChangeKeepsTheOldSnapshotAndAddsTheNewOne() throws Exception {
        createBooking();
        mockMvc.perform(put("/api/bookings/3").contentType(MediaType.APPLICATION_JSON)
                .content(CHANGED_BOOKING)).andExpect(status().isOk());

        history(3)
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].booking.checkOut").value("2027-01-11"))
                .andExpect(jsonPath("$[1].type").value("CHANGED"))
                .andExpect(jsonPath("$[1].booking.checkOut").value("2027-01-12"));
    }

    @Test
    void historySurvivesACancellation() throws Exception {
        createBooking();
        mockMvc.perform(delete("/api/bookings/3")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/bookings/3")).andExpect(status().isNotFound());
        history(3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].type").value("CANCELLED"))
                .andExpect(jsonPath("$[1].booking.guestName").value("Nana Asante"));
    }

    @Test
    void aRefusedChangeRecordsNothing() throws Exception {
        mockMvc.perform(put("/api/bookings/2").contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_BOOKING.replace("\"cabinId\":3", "\"cabinId\":2")
                                .replace("2027-01-08", "2026-12-21")
                                .replace("2027-01-11", "2026-12-24")))
                .andExpect(status().isConflict());

        history(2).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aBookingFromBeforeHistoryExistedHasAnEmptyHistory() throws Exception {
        history(1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anUnknownBookingIsNotFound() throws Exception {
        history(99)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
