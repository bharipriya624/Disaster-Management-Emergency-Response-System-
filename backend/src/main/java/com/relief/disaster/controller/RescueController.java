package com.relief.disaster.controller;

import com.relief.disaster.dto.rescue.RescueDtos.CreateRescueTeamRequest;
import com.relief.disaster.dto.rescue.RescueDtos.DispatchRescueRequest;
import com.relief.disaster.dto.rescue.RescueDtos.RescueMissionResponse;
import com.relief.disaster.dto.rescue.RescueDtos.RescueTeamResponse;
import com.relief.disaster.dto.rescue.RescueDtos.UpdateMissionStatusRequest;
import com.relief.disaster.dto.rescue.RescueDtos.UpdateRescueTeamStatusRequest;
import com.relief.disaster.entity.enums.MissionStatus;
import com.relief.disaster.entity.enums.RescueTeamStatus;
import com.relief.disaster.service.RescueService;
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
@RequestMapping("/api/rescue")
@Tag(name = "Rescue Team Management", description = "Rescue team registry, mission dispatch, and field progress updates")
public class RescueController {

    private final RescueService rescueService;

    public RescueController(RescueService rescueService) {
        this.rescueService = rescueService;
    }

    @PostMapping("/teams")
    @PreAuthorize("hasRole('AUTHORITY')")
    @Operation(summary = "Register a new rescue team")
    public ResponseEntity<RescueTeamResponse> registerTeam(@Valid @RequestBody CreateRescueTeamRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(rescueService.registerTeam(request));
    }

    @GetMapping("/teams")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','COORDINATOR')")
    @Operation(summary = "List rescue teams with optional status filter")
    public ResponseEntity<List<RescueTeamResponse>> listTeams(
            @RequestParam(required = false) RescueTeamStatus status
    ) {
        return ResponseEntity.ok(rescueService.listTeams(status));
    }

    @GetMapping("/teams/{id}")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','COORDINATOR')")
    @Operation(summary = "Get rescue team details by ID")
    public ResponseEntity<RescueTeamResponse> getTeam(
            @PathVariable @Positive(message = "Team ID must be positive") Long id
    ) {
        return ResponseEntity.ok(rescueService.getTeam(id));
    }

    @PatchMapping("/teams/{id}/status")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD')")
    @Operation(summary = "Update rescue team availability status (AVAILABLE, DEPLOYED, OFF_DUTY)")
    public ResponseEntity<RescueTeamResponse> updateTeamStatus(
            @PathVariable @Positive(message = "Team ID must be positive") Long id,
            @Valid @RequestBody UpdateRescueTeamStatusRequest request
    ) {
        return ResponseEntity.ok(rescueService.updateTeamStatus(id, request.status()));
    }

    @PostMapping("/dispatch")
    @PreAuthorize("hasRole('AUTHORITY')")
    @Operation(summary = "Dispatch an available rescue team to a pending distress request")
    public ResponseEntity<RescueMissionResponse> dispatch(@Valid @RequestBody DispatchRescueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(rescueService.dispatchTeam(request));
    }

    @GetMapping("/missions")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','COORDINATOR')")
    @Operation(summary = "List rescue missions with optional status or team filter")
    public ResponseEntity<List<RescueMissionResponse>> listMissions(
            @RequestParam(required = false) MissionStatus status,
            @RequestParam(required = false) @Positive(message = "Team ID must be positive") Long teamId
    ) {
        return ResponseEntity.ok(rescueService.listMissions(status, teamId));
    }

    @GetMapping("/missions/{id}")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','COORDINATOR')")
    @Operation(summary = "Get rescue mission details by ID")
    public ResponseEntity<RescueMissionResponse> getMission(
            @PathVariable @Positive(message = "Mission ID must be positive") Long id
    ) {
        return ResponseEntity.ok(rescueService.getMission(id));
    }

    @PatchMapping("/missions/{missionId}/status")
    @PreAuthorize("hasAnyRole('RESCUE_LEAD','AUTHORITY')")
    @Operation(summary = "Update rescue mission status (ASSIGNED -> EN_ROUTE -> IN_PROGRESS -> COMPLETED)")
    public ResponseEntity<RescueMissionResponse> updateMissionStatus(
            @PathVariable @Positive(message = "Mission ID must be positive") Long missionId,
            @Valid @RequestBody UpdateMissionStatusRequest request
    ) {
        return ResponseEntity.ok(rescueService.updateMissionStatus(missionId, request));
    }
}
