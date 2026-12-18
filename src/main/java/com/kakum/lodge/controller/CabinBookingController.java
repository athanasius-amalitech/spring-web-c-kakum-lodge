package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookCabinRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.service.BookingService;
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

@RestController
@RequestMapping("/api/cabins/{cabinId}/bookings")
public class CabinBookingController {

    private final BookingService service;

    public CabinBookingController(BookingService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> book(@PathVariable Long cabinId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody BookCabinRequest request) {
        BookingResponse booked = service.book(cabinId, idempotencyKey, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/bookings/{id}").buildAndExpand(booked.id()).toUri();
        return ResponseEntity.created(location).body(booked);
    }
}
