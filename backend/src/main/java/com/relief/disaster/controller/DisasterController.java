package com.relief.disaster.controller;

import com.relief.disaster.dto.disaster.DisasterDtos.CreateDisasterRequest;
import com.relief.disaster.dto.disaster.DisasterDtos.DisasterResponse;
import com.relief.disaster.dto.disaster.DisasterDtos.UpdateDisasterStatusRequest;
import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.service.DisasterIncidentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api/disasters")
@Tag(name = "Disaster Reporting", description = "Disaster incident registration, filtering, and lifecycle updates")
public class DisasterController {

    private final DisasterIncidentService disasterIncidentService;

    public DisasterController(DisasterIncidentService disasterIncidentService) {
        this.disasterIncidentService = disasterIncidentService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','COORDINATOR','CITIZEN')")
    @Operation(summary = "Report a disaster incident with duplicate detection and CRITICAL severity escalation")
    public ResponseEntity<DisasterResponse> reportIncident(@Valid @RequestBody CreateDisasterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(disasterIncidentService.reportIncident(request));
    }

    @GetMapping
    @Operation(summary = "List disaster incidents with optional status, severity, or location filters")
    public ResponseEntity<List<DisasterResponse>> listIncidents(
            @RequestParam(required = false) DisasterStatus status,
            @RequestParam(required = false) SeverityLevel severity,
            @RequestParam(required = false) String location
    ) {
        return ResponseEntity.ok(disasterIncidentService.listIncidents(status, severity, location));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a disaster incident by ID")
    public ResponseEntity<DisasterResponse> getIncident(
            @PathVariable @Positive(message = "Disaster incident ID must be positive") Long id
    ) {
        return ResponseEntity.ok(disasterIncidentService.getIncident(id));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('AUTHORITY')")
    @Operation(summary = "Update disaster incident lifecycle status")
    public ResponseEntity<DisasterResponse> updateStatus(
            @PathVariable @Positive(message = "Disaster incident ID must be positive") Long id,
            @Valid @RequestBody UpdateDisasterStatusRequest request
    ) {
        return ResponseEntity.ok(disasterIncidentService.updateStatus(id, request.status()));
    }
}
