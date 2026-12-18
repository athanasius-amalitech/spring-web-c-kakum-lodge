package com.kakum.lodge.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AvailabilityResponse(Long cabinId, List<Night> nights) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Night(LocalDate date, boolean available, BigDecimal rate) {

        public static Night free(LocalDate date, BigDecimal rate) {
            return new Night(date, true, rate);
        }

        public static Night booked(LocalDate date) {
            return new Night(date, false, null);
        }
    }
}
