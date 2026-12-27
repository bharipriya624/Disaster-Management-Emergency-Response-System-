package com.relief.disaster.controller;

import com.relief.disaster.dto.disaster.DisasterDtos.CreateDistressRequest;
import com.relief.disaster.dto.disaster.DisasterDtos.DistressResponse;
import com.relief.disaster.dto.disaster.DisasterDtos.UpdateDistressStatusRequest;
import com.relief.disaster.entity.enums.DistressStatus;
import com.relief.disaster.security.AppUserPrincipal;
import com.relief.disaster.service.DistressRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api/distress-requests")
@Tag(name = "Distress Requests", description = "Emergency distress call intake and immediate-dispatch triage")
public class DistressRequestController {

    private final DistressRequestService distressRequestService;

    public DistressRequestController(DistressRequestService distressRequestService) {
        this.distressRequestService = distressRequestService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CITIZEN','AUTHORITY','RESCUE_LEAD','COORDINATOR')")
    @Operation(summary = "Submit an emergency distress request")
    public ResponseEntity<DistressResponse> submitDistressRequest(@Valid @RequestBody CreateDistressRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(distressRequestService.submitDistressRequest(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','COORDINATOR')")
    @Operation(summary = "List emergency distress requests ordered by immediate priority")
    public ResponseEntity<List<DistressResponse>> listDistressRequests(
            @RequestParam(required = false) DistressStatus status,
            @RequestParam(required = false) Boolean flaggedImmediate,
            @RequestParam(required = false) String location
    ) {
        return ResponseEntity.ok(distressRequestService.listRequests(status, flaggedImmediate, location));
    }

    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','COORDINATOR')")
    @Operation(summary = "List pending distress requests sorted by immediate priority")
    public ResponseEntity<List<DistressResponse>> listPending() {
        return ResponseEntity.ok(distressRequestService.listPending());
    }

    @GetMapping("/my")
    @Operation(summary = "List distress requests submitted by the current authenticated user")
    public ResponseEntity<List<DistressResponse>> listMyRequests(
            @AuthenticationPrincipal AppUserPrincipal principal
    ) {
        if (principal == null) {
            throw new AuthenticationCredentialsNotFoundException("Authenticated user principal is required");
        }
        return ResponseEntity.ok(distressRequestService.listMyRequests(principal.getId()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','COORDINATOR','CITIZEN')")
    @Operation(summary = "Get a distress request by ID")
    public ResponseEntity<DistressResponse> getDistressRequest(
            @PathVariable @Positive(message = "Distress request ID must be positive") Long id
    ) {
        return ResponseEntity.ok(distressRequestService.getRequest(id));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD')")
    @Operation(summary = "Update emergency distress request status")
    public ResponseEntity<DistressResponse> updateStatus(
            @PathVariable @Positive(message = "Distress request ID must be positive") Long id,
            @Valid @RequestBody UpdateDistressStatusRequest request
    ) {
        return ResponseEntity.ok(distressRequestService.updateStatus(id, request.status()));
    }
}
