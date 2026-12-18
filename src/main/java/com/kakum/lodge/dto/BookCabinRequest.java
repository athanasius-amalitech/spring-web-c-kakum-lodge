package com.kakum.lodge.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

public record BookCabinRequest(
        @NotNull LocalDate checkIn,
        @NotNull LocalDate checkOut,
        @Min(1) int guests,
        @NotBlank String guestName,
        @NotBlank
        @Pattern(regexp = InputPatterns.PHONE, message = InputPatterns.PHONE_MESSAGE)
        String phone) {
}
