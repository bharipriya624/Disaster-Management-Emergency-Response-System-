package com.relief.disaster.controller;

import com.relief.disaster.dto.shelter.ShelterDtos.CreateShelterRequest;
import com.relief.disaster.dto.shelter.ShelterDtos.EvacueeResponse;
import com.relief.disaster.dto.shelter.ShelterDtos.RegisterEvacueeRequest;
import com.relief.disaster.dto.shelter.ShelterDtos.ShelterResponse;
import com.relief.disaster.dto.shelter.ShelterDtos.UpdateEvacueeTreatmentRequest;
import com.relief.disaster.dto.shelter.ShelterDtos.UpdateShelterStatusRequest;
import com.relief.disaster.entity.enums.ShelterStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import com.relief.disaster.service.ShelterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/shelters")
@Tag(name = "Emergency Shelter & Evacuee Support", description = "Shelter capacity enforcement, evacuee check-in, and medical triage")
public class ShelterController {

    private final ShelterService shelterService;

    public ShelterController(ShelterService shelterService) {
        this.shelterService = shelterService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('AUTHORITY','COORDINATOR')")
    @Operation(summary = "Create an emergency relief shelter")
    public ResponseEntity<ShelterResponse> createShelter(@Valid @RequestBody CreateShelterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(shelterService.createShelter(request));
    }

    @GetMapping
    @Operation(summary = "List relief shelters with real-time occupancy and capacity percentages")
    public ResponseEntity<List<ShelterResponse>> listShelters(
            @RequestParam(required = false) ShelterStatus status,
            @RequestParam(required = false) String location
    ) {
        return ResponseEntity.ok(shelterService.listShelters(status, location));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get shelter details by ID")
    public ResponseEntity<ShelterResponse> getShelter(@PathVariable Long id) {
        return ResponseEntity.ok(shelterService.getShelter(id));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('AUTHORITY','COORDINATOR')")
    @Operation(summary = "Update shelter operational status (PRE_OPENED, OPEN, FULL, CLOSED)")
    public ResponseEntity<ShelterResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateShelterStatusRequest request
    ) {
        return ResponseEntity.ok(shelterService.updateShelterStatus(id, request.status()));
    }

    @PostMapping("/{shelterId}/evacuees")
    @PreAuthorize("hasAnyRole('COORDINATOR','AUTHORITY')")
    @Operation(summary = "Register a displaced individual at a shelter (blocks at 100%, alerts at >=85%)")
    public ResponseEntity<EvacueeResponse> registerEvacuee(
            @PathVariable Long shelterId,
            @Valid @RequestBody RegisterEvacueeRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(shelterService.registerEvacuee(shelterId, request));
    }

    @GetMapping("/{shelterId}/evacuees")
    @PreAuthorize("hasAnyRole('COORDINATOR','AUTHORITY')")
    @Operation(summary = "List displaced individuals registered at a shelter")
    public ResponseEntity<List<EvacueeResponse>> listEvacueesByShelter(@PathVariable Long shelterId) {
        return ResponseEntity.ok(shelterService.listEvacueesByShelter(shelterId));
    }

    @GetMapping("/evacuees")
    @PreAuthorize("hasAnyRole('COORDINATOR','AUTHORITY')")
    @Operation(summary = "List all registered evacuees across shelters")
    public ResponseEntity<List<EvacueeResponse>> listAllEvacuees(
            @RequestParam(required = false) UrgencyLevel urgency
    ) {
        return ResponseEntity.ok(shelterService.listAllEvacuees(urgency));
    }

    @PatchMapping("/evacuees/{evacueeId}/treatment")
    @PreAuthorize("hasAnyRole('COORDINATOR','AUTHORITY')")
    @Operation(summary = "Update medical triage and treatment status for an evacuee")
    public ResponseEntity<EvacueeResponse> updateEvacueeTreatment(
            @PathVariable Long evacueeId,
            @Valid @RequestBody UpdateEvacueeTreatmentRequest request
    ) {
        return ResponseEntity.ok(shelterService.updateEvacueeTreatment(evacueeId, request));
    }
}
