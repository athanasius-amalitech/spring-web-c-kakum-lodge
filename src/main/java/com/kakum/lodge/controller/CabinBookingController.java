package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookCabinRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Book a cabin", description = "Retry-safe booking")
@RestController
@RequestMapping("/api/cabins/{cabinId}/bookings")
public class CabinBookingController {

    private final BookingService service;

    public CabinBookingController(BookingService service) {
        this.service = service;
    }

    @Operation(summary = "Book a cabin",
            description = "Send the same Idempotency-Key on every retry of one booking attempt. "
                    + "A retry gets the original 201 back and creates nothing new. Keys are "
                    + "kept for 24 hours, and only a successful booking uses one up.")
    @ApiResponse(responseCode = "201",
            description = "Booked, or a retry of a booking already made",
            headers = @Header(name = "Location", description = "/api/bookings/{id}"),
            content = @Content(schema = @Schema(implementation = BookingResponse.class)))
    @ApiResponse(responseCode = "400", description = "Missing, blank or over-long key, "
            + "invalid field, check-out not after check-in, or more guests than the cabin sleeps")
    @ApiResponse(responseCode = "404", description = "Unknown cabin")
    @ApiResponse(responseCode = "409", description = "The dates overlap another booking; "
            + "the key is not used up")
    @ApiResponse(responseCode = "422", description = "The key was already used for a "
            + "different request")
    @PostMapping
    public ResponseEntity<BookingResponse> book(@PathVariable Long cabinId,
            @Parameter(description = "A UUID the client makes once per booking attempt. "
                    + "At most 64 characters.",
                    example = "6f1c2a9e-4b7d-4e0a-9c3f-2d8b1a7e5c40",
                    schema = @Schema(maxLength = 64))
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody BookCabinRequest request) {
        BookingResponse booked = service.book(cabinId, idempotencyKey, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/bookings/{id}").buildAndExpand(booked.id()).toUri();
        return ResponseEntity.created(location).body(booked);
    }
}
