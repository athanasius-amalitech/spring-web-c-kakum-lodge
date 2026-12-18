package com.kakum.lodge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

@Schema(description = "Send only the fields to change. A field left out, or sent as null, "
        + "keeps its current value.")
public record PatchBookingRequest(
        Long cabinId,
        LocalDate checkIn,
        LocalDate checkOut,
        @Min(1) Integer guests,
        @Pattern(regexp = PatchBookingRequest.HAS_TEXT, message = "must not be blank")
        String guestName,
        @Pattern(regexp = PatchBookingRequest.HAS_TEXT, message = "must not be blank")
        String phone) {

    static final String HAS_TEXT = "(?s).*\\S.*";
}
