package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Seeded: booking 1 is Efua Sarpong in cabin 2 (900 a night) from 2026-12-20 to 2026-12-23.
// Booking 2 is in cabin 1 from 2026-12-27 to 2026-12-29.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingPatchApiTest {

    private static final MediaType MERGE_PATCH = MediaType.parseMediaType(
            "application/merge-patch+json");

    @Autowired
    private MockMvc mockMvc;

    private ResultActions patchBooking(long id, String body) throws Exception {
        return mockMvc.perform(patch("/api/bookings/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void changesOnlyTheDatesSent() throws Exception {
        patchBooking(1, "{\"checkIn\":\"2026-12-21\",\"checkOut\":\"2026-12-24\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkIn").value("2026-12-21"))
                .andExpect(jsonPath("$.checkOut").value("2026-12-24"))
                .andExpect(jsonPath("$.cabinId").value(2))
                .andExpect(jsonPath("$.guests").value(3))
                .andExpect(jsonPath("$.guestName").value("Efua Sarpong"))
                .andExpect(jsonPath("$.phone").value("0246677889"));
    }

    @Test
    void changesOnlyTheGuestName() throws Exception {
        patchBooking(1, "{\"guestName\":\"Efua Mensah\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guestName").value("Efua Mensah"))
                .andExpect(jsonPath("$.checkIn").value("2026-12-20"));
    }

    @Test
    void theChangeIsSaved() throws Exception {
        patchBooking(1, "{\"guests\":2}").andExpect(status().isOk());

        mockMvc.perform(get("/api/bookings/1")).andExpect(jsonPath("$.guests").value(2));
    }

    @Test
    void acceptsTheMergePatchMediaType() throws Exception {
        mockMvc.perform(patch("/api/bookings/1").contentType(MERGE_PATCH)
                        .content("{\"guests\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guests").value(2));
    }

    @Test
    void aNullFieldKeepsItsValue() throws Exception {
        patchBooking(1, "{\"guestName\":null,\"guests\":2}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guestName").value("Efua Sarpong"));
    }

    @Test
    void anEmptyPatchChangesNothing() throws Exception {
        patchBooking(1, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkIn").value("2026-12-20"))
                .andExpect(jsonPath("$.guestName").value("Efua Sarpong"));
    }

    @Test
    void aCheckOutBeforeTheCurrentCheckInIsABadRequest() throws Exception {
        patchBooking(1, "{\"checkOut\":\"2026-12-19\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Check-out must be after check-in"));
    }

    @Test
    void invalidFieldsAreListed() throws Exception {
        patchBooking(1, "{\"guests\":0,\"guestName\":\"  \",\"phone\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.guests").exists())
                .andExpect(jsonPath("$.fields.guestName").value("must not be blank"))
                .andExpect(jsonPath("$.fields.phone")
                        .value("must be 7 to 20 digits or spaces, with an optional +"));
    }

    @Test
    void anUnknownBookingIsNotFound() throws Exception {
        patchBooking(99, "{\"guests\":2}").andExpect(status().isNotFound());
    }

    @Test
    void anUnknownCabinIsNotFound() throws Exception {
        patchBooking(1, "{\"cabinId\":99}").andExpect(status().isNotFound());
    }

    @Test
    void datesThatOverlapAnotherBookingAreAConflict() throws Exception {
        patchBooking(2, "{\"cabinId\":2,\"checkIn\":\"2026-12-21\",\"checkOut\":\"2026-12-24\"}")
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/bookings/2")).andExpect(jsonPath("$.cabinId").value(1));
    }

    @Test
    void shiftingABookingOverItsOwnNightsIsAllowed() throws Exception {
        patchBooking(1, "{\"checkIn\":\"2026-12-19\",\"checkOut\":\"2026-12-22\"}")
                .andExpect(status().isOk());
    }

    @Test
    void aPatchIsRecordedInTheHistory() throws Exception {
        patchBooking(1, "{\"guests\":2}");

        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("CHANGED"))
                .andExpect(jsonPath("$[0].booking.guests").value(2));
    }

    @Test
    void extendingAStayKeepsAgreedRates() throws Exception {
        mockMvc.perform(post("/api/cabins/2/bookings").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":2,
                                 "guestName":"Ama Mensah","phone":"0241112233"}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/cabins/2").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Riverside\",\"sleeps\":4,\"nightlyRate\":1000.00}"))
                .andExpect(status().isOk());

        patchBooking(3, "{\"checkOut\":\"2027-02-04\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price.nights[0].rate").value(900.0))
                .andExpect(jsonPath("$.price.nights[2].rate").value(1000.0))
                .andExpect(jsonPath("$.price.total").value(2800.0));
    }
}
