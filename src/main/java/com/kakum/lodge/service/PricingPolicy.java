package com.kakum.lodge.service;

import com.kakum.lodge.model.Cabin;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Decides what one night in a cabin costs. Seasonal pricing is a new implementation of this
 * interface; booking code does not change.
 */
public interface PricingPolicy {

    BigDecimal rateFor(Cabin cabin, LocalDate night);
}
