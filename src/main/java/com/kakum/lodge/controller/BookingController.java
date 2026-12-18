package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.dto.PatchBookingRequest;
import com.kakum.lodge.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Bookings", description = "Front desk booking management")
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private static final String MERGE_PATCH_JSON = "application/merge-patch+json";

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @Operation(summary = "List bookings, optionally for one cabin")
    @ApiResponse(responseCode = "200", description = "The bookings")
    @ApiResponse(responseCode = "400", description = "cabinId is not a number")
    @GetMapping
    public List<BookingResponse> list(@RequestParam(required = false) Long cabinId) {
        return service.list(cabinId);
    }

    @Operation(summary = "Fetch one booking")
    @ApiResponse(responseCode = "200", description = "The booking")
    @ApiResponse(responseCode = "400", description = "id is not a number")
    @ApiResponse(responseCode = "404", description = "Unknown booking")
    @GetMapping("/{id}")
    public BookingResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Every event for a booking, oldest first",
            description = "Still available after the booking is cancelled. Bookings made "
                    + "before history existed start with an empty list.")
    @ApiResponse(responseCode = "200", description = "The events")
    @ApiResponse(responseCode = "404", description = "No booking with this id ever existed")
    @GetMapping("/{id}/history")
    public List<BookingEventResponse> history(@PathVariable Long id) {
        return service.history(id);
    }

    @Operation(summary = "Make a booking",
            description = "Not retry-safe: use POST /api/cabins/{cabinId}/bookings for that.")
    @ApiResponse(responseCode = "201", description = "Booked",
            headers = @Header(name = "Location", description = "/api/bookings/{id}"),
            content = @Content(schema = @Schema(implementation = BookingResponse.class)))
    @ApiResponse(responseCode = "400", description = "Invalid field, or check-out not after "
            + "check-in")
    @ApiResponse(responseCode = "404", description = "Unknown cabin")
    @ApiResponse(responseCode = "409", description = "The dates overlap another booking")
    @PostMapping
    public ResponseEntity<BookingResponse> create(@Valid @RequestBody BookingRequest request) {
        BookingResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/bookings/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Change a booking",
            description = "Nights already booked keep their agreed rate. New nights, or every "
                    + "night after a move to another cabin, get today's rate.")
    @ApiResponse(responseCode = "200", description = "The changed booking")
    @ApiResponse(responseCode = "400", description = "Invalid field, or check-out not after "
            + "check-in")
    @ApiResponse(responseCode = "404", description = "Unknown booking or cabin")
    @ApiResponse(responseCode = "409", description = "The dates overlap another booking")
    @PutMapping("/{id}")
    public BookingResponse update(@PathVariable Long id,
            @Valid @RequestBody BookingRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Change part of a booking",
            description = "Send only the fields to change, as a JSON merge patch. A field left "
                    + "out, or sent as null, keeps its current value. The same rules as PUT "
                    + "apply to the result: dates, overlap, and agreed rates kept.")
    @ApiResponse(responseCode = "200", description = "The changed booking")
    @ApiResponse(responseCode = "400", description = "Invalid field, or check-out not after "
            + "check-in once the change is applied")
    @ApiResponse(responseCode = "404", description = "Unknown booking or cabin")
    @ApiResponse(responseCode = "409", description = "The new dates overlap another booking")
    @PatchMapping(value = "/{id}", consumes = {MERGE_PATCH_JSON, MediaType.APPLICATION_JSON_VALUE})
    public BookingResponse patch(@PathVariable Long id,
            @Valid @RequestBody PatchBookingRequest patch) {
        return service.patch(id, patch);
    }

    @Operation(summary = "Cancel a booking", description = "Its history is kept.")
    @ApiResponse(responseCode = "204", description = "Cancelled")
    @ApiResponse(responseCode = "404", description = "Unknown booking")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

}
