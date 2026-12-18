package com.kakum.lodge.service;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.NightlyRate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class StayPricer {

    private final PricingPolicy policy;

    public StayPricer(PricingPolicy policy) {
        this.policy = policy;
    }

    /**
     * Prices each night from check-in up to (not including) check-out. A night that already has
     * an agreed rate keeps it, so a later rate change never alters what the guest agreed to.
     */
    public List<NightlyRate> price(Cabin cabin, LocalDate checkIn, LocalDate checkOut,
            List<NightlyRate> agreed) {
        Map<LocalDate, BigDecimal> agreedByNight = agreed.stream()
                .collect(Collectors.toMap(NightlyRate::night, NightlyRate::rate));
        return checkIn.datesUntil(checkOut)
                .map(night -> new NightlyRate(night, agreedByNight.containsKey(night)
                        ? agreedByNight.get(night)
                        : policy.rateFor(cabin, night)))
                .toList();
    }
}
