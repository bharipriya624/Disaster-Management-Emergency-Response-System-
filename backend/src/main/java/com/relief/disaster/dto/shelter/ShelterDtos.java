package com.relief.disaster.dto.shelter;

import com.relief.disaster.entity.enums.ShelterStatus;
import com.relief.disaster.entity.enums.TreatmentStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class ShelterDtos {

    private ShelterDtos() {
    }

    public record CreateShelterRequest(
            @NotBlank(message = "Shelter name is required")
            @Size(max = 180, message = "Shelter name must be at most 180 characters")
            String name,

            @NotBlank(message = "Location is required")
            @Size(max = 180, message = "Location must be at most 180 characters")
            String location,

            @Min(value = 1, message = "Max capacity must be at least 1")
            @Max(value = 1000000, message = "Max capacity must be at most 1000000")
            int maxCapacity,

            @NotBlank(message = "Contact person is required")
            @Size(max = 120, message = "Contact person must be at most 120 characters")
            String contactPerson,

            ShelterStatus status
    ) {
    }

    public record UpdateShelterStatusRequest(
            @NotNull(message = "Shelter status is required")
            ShelterStatus status
    ) {
    }

    public record ShelterResponse(
            Long id,
            String name,
            String location,
            int maxCapacity,
            int currentOccupancy,
            int availableSpots,
            double occupancyPercent,
            boolean nearCapacityWarning,
            String contactPerson,
            ShelterStatus status,
            Instant createdAt
    ) {
    }

    public record RegisterEvacueeRequest(
            @NotBlank(message = "Full name is required")
            @Size(max = 150, message = "Full name must be at most 150 characters")
            String fullName,

            @NotNull(message = "Age is required")
            @Min(value = 0, message = "Age cannot be negative")
            @Max(value = 120, message = "Age must be realistic")
            Integer age,

            @Size(max = 120, message = "Family group must be at most 120 characters")
            String familyGroup,

            @Size(max = 500, message = "Medical need must be at most 500 characters")
            String medicalNeed,

            @NotNull(message = "Urgency is required")
            UrgencyLevel urgency
    ) {
    }

    public record UpdateEvacueeTreatmentRequest(
            @NotNull(message = "Treatment status is required")
            TreatmentStatus treatmentStatus,

            @Size(max = 500, message = "Medical note must be at most 500 characters")
            String assignedMedicalNote
    ) {
    }

    public record EvacueeResponse(
            Long id,
            Long shelterId,
            String shelterName,
            String fullName,
            int age,
            String familyGroup,
            String medicalNeed,
            UrgencyLevel urgency,
            TreatmentStatus treatmentStatus,
            String assignedMedicalNote,
            boolean checkedOut,
            Instant checkedInAt,
            Instant updatedAt
    ) {
    }
}
