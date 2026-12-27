package com.relief.disaster.dto.disaster;

import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.entity.enums.DisasterType;
import com.relief.disaster.entity.enums.DistressStatus;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.entity.enums.UrgencyLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class DisasterDtos {

    private DisasterDtos() {
    }

    public record CreateDisasterRequest(
            @NotBlank(message = "Title is required")
            @Size(max = 180, message = "Title must be at most 180 characters")
            String title,

            @NotNull(message = "Disaster type is required")
            DisasterType disasterType,

            @NotBlank(message = "Location is required")
            @Size(max = 180, message = "Location must be at most 180 characters")
            String location,

            @NotNull(message = "Severity is required")
            SeverityLevel severity,

            @NotBlank(message = "Description is required")
            @Size(max = 2000, message = "Description must be at most 2000 characters")
            String description
    ) {
    }

    public record UpdateDisasterStatusRequest(
            @NotNull(message = "Status is required")
            DisasterStatus status
    ) {
    }

    public record DisasterResponse(
            Long id,
            String title,
            DisasterType disasterType,
            String location,
            SeverityLevel severity,
            String description,
            DisasterStatus status,
            String reportedByName,
            String reportedByEmail,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CreateDistressRequest(
            @Positive(message = "Disaster incident ID must be positive")
            Long disasterIncidentId,

            @NotBlank(message = "Caller name is required")
            @Size(max = 120, message = "Caller name must be at most 120 characters")
            String callerName,

            @Size(max = 40, message = "Contact phone must be at most 40 characters")
            String contactPhone,

            @NotBlank(message = "Location is required")
            @Size(max = 180, message = "Location must be at most 180 characters")
            String location,

            @NotBlank(message = "Description is required")
            @Size(max = 1500, message = "Description must be at most 1500 characters")
            String description,

            @NotNull(message = "Urgency is required")
            UrgencyLevel urgency
    ) {
    }

    public record UpdateDistressStatusRequest(
            @NotNull(message = "Distress status is required")
            DistressStatus status
    ) {
    }

    public record DistressResponse(
            Long id,
            Long disasterIncidentId,
            String disasterTitle,
            String callerName,
            String contactPhone,
            String location,
            String description,
            UrgencyLevel urgency,
            boolean flaggedImmediate,
            DistressStatus status,
            String reporterEmail,
            Instant createdAt
    ) {
    }
}
