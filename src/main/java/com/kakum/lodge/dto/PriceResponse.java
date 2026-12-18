package com.kakum.lodge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PriceResponse(List<Night> nights, BigDecimal total) {

    @Schema(name = "PricedNight")
    public record Night(LocalDate date, BigDecimal rate) {
    }
}
