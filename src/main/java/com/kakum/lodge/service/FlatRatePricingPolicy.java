package com.kakum.lodge.service;

import com.kakum.lodge.model.Cabin;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

@Component
public class FlatRatePricingPolicy implements PricingPolicy {

    @Override
    public BigDecimal rateFor(Cabin cabin, LocalDate night) {
        return cabin.getNightlyRate();
    }
}
