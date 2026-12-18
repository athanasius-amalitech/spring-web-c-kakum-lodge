package com.kakum.lodge.service;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.NightlyRate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StayPricerTest {

    private static final Cabin RIVERSIDE = new Cabin(2L, "Riverside", 4, new BigDecimal("900.00"));
    private static final LocalDate FEB_1 = LocalDate.of(2027, 2, 1);
    private static final LocalDate FEB_2 = LocalDate.of(2027, 2, 2);
    private static final LocalDate FEB_3 = LocalDate.of(2027, 2, 3);

    private final StayPricer pricer = new StayPricer(new FlatRatePricingPolicy());

    @Test
    void pricesEveryNightButNotTheCheckOutDay() {
        List<NightlyRate> rates = pricer.price(RIVERSIDE, FEB_1, FEB_3, List.of());

        assertThat(rates).containsExactly(
                new NightlyRate(FEB_1, new BigDecimal("900.00")),
                new NightlyRate(FEB_2, new BigDecimal("900.00")));
    }

    @Test
    void keepsAnAgreedRateForANightItAlreadyHas() {
        List<NightlyRate> agreed = List.of(new NightlyRate(FEB_1, new BigDecimal("700.00")));

        List<NightlyRate> rates = pricer.price(RIVERSIDE, FEB_1, FEB_3, agreed);

        assertThat(rates).containsExactly(
                new NightlyRate(FEB_1, new BigDecimal("700.00")),
                new NightlyRate(FEB_2, new BigDecimal("900.00")));
    }
}
