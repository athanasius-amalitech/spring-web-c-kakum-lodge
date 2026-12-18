package com.kakum.lodge.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AvailabilityResponse(Long cabinId, List<Night> nights) {

    @Schema(name = "CalendarNight")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Night(
            LocalDate date,
            boolean available,
            @Schema(description = "Present only when the night is free") BigDecimal rate) {

        public static Night free(LocalDate date, BigDecimal rate) {
            return new Night(date, true, rate);
        }

        public static Night booked(LocalDate date) {
            return new Night(date, false, null);
        }
    }
}
