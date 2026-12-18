package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Seeded: cabin 2 (900 a night) is booked by Efua Sarpong from 2026-12-20 to 2026-12-23.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AvailabilityApiTest {

    @Autowired
    private MockMvc mockMvc;

    private ResultActions availability(long cabinId, String from, String to) throws Exception {
        return mockMvc.perform(get("/api/cabins/{cabinId}/availability", cabinId)
                .param("from", from)
                .param("to", to));
    }

    @Test
    void showsBookedNightsAndPricesFreeOnes() throws Exception {
        availability(2, "2026-12-19", "2026-12-25")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cabinId").value(2))
                .andExpect(jsonPath("$.nights.length()").value(6))
                .andExpect(jsonPath("$.nights[0].date").value("2026-12-19"))
                .andExpect(jsonPath("$.nights[0].available").value(true))
                .andExpect(jsonPath("$.nights[0].rate").value(900.0))
                .andExpect(jsonPath("$.nights[1].available").value(false))
                .andExpect(jsonPath("$.nights[2].available").value(false))
                .andExpect(jsonPath("$.nights[3].available").value(false));
    }

    @Test
    void theCheckOutDayIsFree() throws Exception {
        availability(2, "2026-12-23", "2026-12-24")
                .andExpect(jsonPath("$.nights[0].available").value(true));
    }

    @Test
    void aBookedNightRevealsNothingAboutTheGuest() throws Exception {
        availability(2, "2026-12-20", "2026-12-21")
                .andExpect(jsonPath("$.nights[0].available").value(false))
                .andExpect(jsonPath("$.nights[0].rate").doesNotExist())
                .andExpect(content().string(not(containsString("Efua"))))
                .andExpect(content().string(not(containsString("0246677889"))));
    }

    @Test
    void aNewBookingShowsUpAsBooked() throws Exception {
        mockMvc.perform(post("/api/cabins/2/bookings").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-02-01","checkOut":"2027-02-02","guests":2,
                                 "guestName":"Ama Mensah","phone":"0241112233"}
                                """))
                .andExpect(status().isCreated());

        availability(2, "2027-02-01", "2027-02-02")
                .andExpect(jsonPath("$.nights[0].available").value(false));
    }

    @Test
    void allowsTheLongestRange() throws Exception {
        availability(2, "2027-01-01", "2027-04-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nights.length()").value(90));
    }

    @Test
    void refusesARangeLongerThanNinetyNights() throws Exception {
        availability(2, "2027-01-01", "2027-04-02")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void refusesAnEmptyRange() throws Exception {
        availability(2, "2027-01-01", "2027-01-01").andExpect(status().isBadRequest());
    }

    @Test
    void refusesABackwardsRange() throws Exception {
        availability(2, "2027-01-05", "2027-01-01").andExpect(status().isBadRequest());
    }

    @Test
    void anUnknownCabinIsNotFound() throws Exception {
        availability(99, "2027-01-01", "2027-01-05").andExpect(status().isNotFound());
    }

    @Test
    void aMissingDateIsABadRequestInTheUsualErrorShape() throws Exception {
        mockMvc.perform(get("/api/cabins/2/availability").param("from", "2027-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.to").value("is required"));
    }

    @Test
    void aMalformedDateIsABadRequestInTheUsualErrorShape() throws Exception {
        availability(2, "01/01/2027", "2027-01-05")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.from").value("has an invalid value"));
    }
}
