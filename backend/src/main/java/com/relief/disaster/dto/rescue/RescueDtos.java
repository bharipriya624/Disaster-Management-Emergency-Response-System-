package com.relief.disaster.dto.rescue;

import com.relief.disaster.entity.enums.MissionStatus;
import com.relief.disaster.entity.enums.RescueTeamStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class RescueDtos {

    private RescueDtos() {
    }

    public record CreateRescueTeamRequest(
            @NotBlank(message = "Team name is required")
            @Size(max = 120, message = "Team name must be at most 120 characters")
            String name,

            @NotBlank(message = "Specialization is required")
            @Size(max = 120, message = "Specialization must be at most 120 characters")
            String specialization,

            @NotBlank(message = "Base zone is required")
            @Size(max = 150, message = "Base zone must be at most 150 characters")
            String baseZone,

            @Min(value = 1, message = "Member count must be at least 1")
            int memberCount,

            Long leadUserId
    ) {
    }

    public record UpdateRescueTeamStatusRequest(
            @NotNull(message = "Team status is required")
            RescueTeamStatus status
    ) {
    }

    public record RescueTeamResponse(
            Long id,
            String name,
            String specialization,
            String baseZone,
            int memberCount,
            Long leadUserId,
            String leadEmail,
            RescueTeamStatus status,
            Instant createdAt
    ) {
    }

    public record DispatchRescueRequest(
            @NotNull(message = "Distress request ID is required")
            Long requestId,

            @NotNull(message = "Rescue team ID is required")
            Long teamId,

            @NotNull(message = "Priority is required")
            UrgencyLevel priority
    ) {
    }

    public record UpdateMissionStatusRequest(
            @NotNull(message = "Mission status is required")
            MissionStatus status,

            @Min(value = 0, message = "Rescued count cannot be negative")
            Integer rescuedCount,

            @Size(max = 1500, message = "Field notes must be at most 1500 characters")
            String fieldNotes
    ) {
    }

    public record RescueMissionResponse(
            Long id,
            Long distressRequestId,
            String distressLocation,
            String callerName,
            Long rescueTeamId,
            String rescueTeamName,
            UrgencyLevel priority,
            MissionStatus status,
            int rescuedCount,
            String fieldNotes,
            String dispatchedByEmail,
            Instant assignedAt,
            Instant updatedAt,
            Instant completedAt
    ) {
    }
}
