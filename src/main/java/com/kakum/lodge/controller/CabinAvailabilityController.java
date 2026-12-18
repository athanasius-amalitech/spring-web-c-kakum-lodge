package com.kakum.lodge.controller;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.service.AvailabilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Availability")
@RestController
@RequestMapping("/api/cabins/{cabinId}/availability")
public class CabinAvailabilityController {

    private final AvailabilityService service;

    public CabinAvailabilityController(AvailabilityService service) {
        this.service = service;
    }

    @Operation(summary = "See which nights are free and what they cost",
            description = "A booked night shows only \"available\": false, never who booked it. "
                    + "This is a snapshot: a booking can still get a 409 if someone books first.")
    @ApiResponse(responseCode = "200", description = "One entry per night")
    @ApiResponse(responseCode = "400", description = "Missing or malformed date, 'to' not after "
            + "'from', or more than 90 nights")
    @ApiResponse(responseCode = "404", description = "Unknown cabin")
    @GetMapping
    public AvailabilityResponse availability(@PathVariable Long cabinId,
            @Parameter(description = "First night", example = "2026-12-19")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Day after the last night, like a check-out date",
                    example = "2026-12-25")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.availability(cabinId, from, to);
    }
}
