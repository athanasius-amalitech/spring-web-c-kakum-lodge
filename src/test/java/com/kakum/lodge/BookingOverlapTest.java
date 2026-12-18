package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Overlap rule on the existing POST and PUT. Seeded booking 1: cabin 2, 2026-12-20 to 2026-12-23.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingOverlapTest {

    @Autowired
    private MockMvc mockMvc;

    private static String body(long cabinId, String checkIn, String checkOut) {
        return """
                {"cabinId":%d,"checkIn":"%s","checkOut":"%s","guests":2,
                 "guestName":"Ama Mensah","phone":"0241112233"}
                """.formatted(cabinId, checkIn, checkOut);
    }

    @ParameterizedTest(name = "{0} to {1} clashes with 20 to 23 Dec")
    @CsvSource({
            "2026-12-21, 2026-12-24",  // starts inside
            "2026-12-18, 2026-12-21",  // ends inside
            "2026-12-21, 2026-12-22",  // sits inside
            "2026-12-19, 2026-12-25",  // wraps around
            "2026-12-20, 2026-12-23"   // same dates
    })
    void refusesAnOverlappingBooking(String checkIn, String checkOut) throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(2, checkIn, checkOut)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(containsString("Cabin 2")))
                .andExpect(jsonPath("$.message").value(not(containsString("Efua"))))
                .andExpect(jsonPath("$.fields").isEmpty());

        // Nothing was saved: cabin 2 still has only its seeded booking.
        mockMvc.perform(get("/api/bookings").param("cabinId", "2"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void allowsCheckInOnTheDayAnotherGuestChecksOut() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(2, "2026-12-23", "2026-12-25")))
                .andExpect(status().isCreated());
    }

    @Test
    void allowsCheckOutOnTheDayAnotherGuestChecksIn() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(2, "2026-12-17", "2026-12-20")))
                .andExpect(status().isCreated());
    }

    @Test
    void allowsTheSameDatesInAnotherCabin() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(3, "2026-12-20", "2026-12-23")))
                .andExpect(status().isCreated());
    }

    @Test
    void updateDoesNotClashWithItself() throws Exception {
        mockMvc.perform(put("/api/bookings/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body(2, "2026-12-19", "2026-12-22")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkIn").value("2026-12-19"));
    }

    @Test
    void refusesAnUpdateOntoAnotherBooking() throws Exception {
        // Booking 2 is in cabin 1; moving it onto booking 1's nights in cabin 2 must fail.
        mockMvc.perform(put("/api/bookings/2").contentType(MediaType.APPLICATION_JSON)
                        .content(body(2, "2026-12-21", "2026-12-24")))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/bookings/2"))
                .andExpect(jsonPath("$.cabinId").value(1));
    }
}
