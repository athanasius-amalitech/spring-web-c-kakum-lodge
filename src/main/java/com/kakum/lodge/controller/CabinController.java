package com.kakum.lodge.controller;

import com.kakum.lodge.dto.CabinRequest;
import com.kakum.lodge.dto.CabinResponse;
import com.kakum.lodge.service.CabinService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@Tag(name = "Cabins")
@RestController
@RequestMapping("/api/cabins")
public class CabinController {

    private final CabinService service;

    public CabinController(CabinService service) {
        this.service = service;
    }

    @Operation(summary = "List the cabins")
    @ApiResponse(responseCode = "200", description = "The cabins")
    @GetMapping
    public List<CabinResponse> list() {
        return service.list();
    }

    @Operation(summary = "Fetch one cabin")
    @ApiResponse(responseCode = "200", description = "The cabin")
    @ApiResponse(responseCode = "400", description = "id is not a number")
    @ApiResponse(responseCode = "404", description = "Unknown cabin")
    @GetMapping("/{id}")
    public CabinResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Add a cabin")
    @ApiResponse(responseCode = "201", description = "Added",
            content = @Content(schema = @Schema(implementation = CabinResponse.class)))
    @ApiResponse(responseCode = "400", description = "Invalid field")
    @PostMapping
    public ResponseEntity<CabinResponse> create(@Valid @RequestBody CabinRequest request) {
        CabinResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/cabins/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Change a cabin",
            description = "A new rate applies to new nights only; existing bookings keep "
                    + "their agreed rates.")
    @ApiResponse(responseCode = "200", description = "The changed cabin")
    @ApiResponse(responseCode = "400", description = "Invalid field")
    @ApiResponse(responseCode = "404", description = "Unknown cabin")
    @PutMapping("/{id}")
    public CabinResponse update(@PathVariable Long id, @Valid @RequestBody CabinRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Remove a cabin")
    @ApiResponse(responseCode = "204", description = "Removed")
    @ApiResponse(responseCode = "404", description = "Unknown cabin")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
