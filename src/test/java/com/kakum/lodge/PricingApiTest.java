package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Seeded rates: cabin 1 = 650, cabin 2 = 900, cabin 3 = 1200 a night.
// A booking made in a test gets id 3.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class PricingApiTest {

    private static final String TWO_NIGHTS = """
            {"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":2,
             "guestName":"Ama Mensah","phone":"0241112233"}
            """;

    @Autowired
    private MockMvc mockMvc;

    private ResultActions bookTwoNightsInCabin2() throws Exception {
        return mockMvc.perform(post("/api/cabins/2/bookings").header("Idempotency-Key", "key-1")
                .contentType(MediaType.APPLICATION_JSON).content(TWO_NIGHTS));
    }

    private void setCabin2RateTo(String rate) throws Exception {
        String cabin = "{\"name\":\"Riverside\",\"sleeps\":4,\"nightlyRate\":%s}".formatted(rate);
        mockMvc.perform(put("/api/cabins/2").contentType(MediaType.APPLICATION_JSON)
                        .content(cabin))
                .andExpect(status().isOk());
    }

    private ResultActions changeBooking3(long cabinId, String checkOut) throws Exception {
        return mockMvc.perform(put("/api/bookings/3").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"cabinId":%d,"checkIn":"2027-02-01","checkOut":"%s","guests":2,
                         "guestName":"Ama Mensah","phone":"0241112233"}
                        """.formatted(cabinId, checkOut)));
    }

    @Test
    void aNewBookingIsPricedNightByNight() throws Exception {
        bookTwoNightsInCabin2()
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price.nights.length()").value(2))
                .andExpect(jsonPath("$.price.nights[0].date").value("2027-02-01"))
                .andExpect(jsonPath("$.price.nights[0].rate").value(900.0))
                .andExpect(jsonPath("$.price.nights[1].date").value("2027-02-02"))
                .andExpect(jsonPath("$.price.total").value(1800.0));
    }

    @Test
    void theOldPostIsPricedToo() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cabinId":3,"checkIn":"2027-01-08","checkOut":"2027-01-11",
                                 "guests":5,"guestName":"Nana Asante","phone":"0277001122"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price.total").value(3600.0));
    }

    @Test
    void aRateChangeDoesNotAlterAnExistingBooking() throws Exception {
        bookTwoNightsInCabin2();

        setCabin2RateTo("1000.00");

        mockMvc.perform(get("/api/bookings/3"))
                .andExpect(jsonPath("$.price.total").value(1800.0));
    }

    @Test
    void aRetryAfterARateChangeReturnsTheAgreedPrice() throws Exception {
        bookTwoNightsInCabin2();
        setCabin2RateTo("1000.00");

        bookTwoNightsInCabin2()
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price.total").value(1800.0));
    }

    @Test
    void extendingAStayKeepsAgreedNightsAndPricesNewNightsAtTodaysRate() throws Exception {
        bookTwoNightsInCabin2();
        setCabin2RateTo("1000.00");

        changeBooking3(2, "2027-02-04")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price.nights[0].rate").value(900.0))
                .andExpect(jsonPath("$.price.nights[1].rate").value(900.0))
                .andExpect(jsonPath("$.price.nights[2].rate").value(1000.0))
                .andExpect(jsonPath("$.price.total").value(2800.0));
    }

    @Test
    void movingToAnotherCabinRepricesEveryNight() throws Exception {
        bookTwoNightsInCabin2();

        changeBooking3(3, "2027-02-03")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price.nights[0].rate").value(1200.0))
                .andExpect(jsonPath("$.price.total").value(2400.0));
    }

    @Test
    void theHistorySnapshotCarriesThePrice() throws Exception {
        bookTwoNightsInCabin2();

        mockMvc.perform(get("/api/bookings/3/history"))
                .andExpect(jsonPath("$[0].booking.price.total").value(1800.0));
    }

    @Test
    void aBookingFromBeforePricingExistedHasNoPrice() throws Exception {
        mockMvc.perform(get("/api/bookings/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(nullValue()));
    }
}
