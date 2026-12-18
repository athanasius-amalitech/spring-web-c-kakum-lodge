package com.kakum.lodge;

import com.kakum.lodge.service.PricingPolicy;
import java.math.BigDecimal;
import java.time.Month;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Proves the extension point: a new PricingPolicy changes prices with no booking code changed.
@SpringBootTest
@AutoConfigureMockMvc
@Import(SeasonalPricingApiTest.DecemberPeakPricing.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SeasonalPricingApiTest {

    private static final BigDecimal PEAK_RATE = new BigDecimal("1500.00");

    @Autowired
    private MockMvc mockMvc;

    @TestConfiguration
    static class DecemberPeakPricing {

        @Bean
        @Primary
        PricingPolicy decemberPeak() {
            return (cabin, night) -> night.getMonth() == Month.DECEMBER
                    ? PEAK_RATE
                    : cabin.getNightlyRate();
        }
    }

    @Test
    void aStayAcrossASeasonChangeIsPricedPerNight() throws Exception {
        mockMvc.perform(post("/api/cabins/2/bookings").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-11-30","checkOut":"2027-12-02","guests":2,
                                 "guestName":"Ama Mensah","phone":"0241112233"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price.nights[0].rate").value(900.0))
                .andExpect(jsonPath("$.price.nights[1].rate").value(1500.0))
                .andExpect(jsonPath("$.price.total").value(2400.0));
    }

    @Test
    void theCalendarShowsSeasonalRates() throws Exception {
        mockMvc.perform(get("/api/cabins/2/availability")
                        .param("from", "2027-11-30")
                        .param("to", "2027-12-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nights.length()").value(2))
                .andExpect(jsonPath("$.nights[0].date").value("2027-11-30"))
                .andExpect(jsonPath("$.nights[0].available").value(true))
                .andExpect(jsonPath("$.nights[0].rate").value(900.0))
                .andExpect(jsonPath("$.nights[1].date").value("2027-12-01"))
                .andExpect(jsonPath("$.nights[1].available").value(true))
                .andExpect(jsonPath("$.nights[1].rate").value(1500.0));
    }
}
