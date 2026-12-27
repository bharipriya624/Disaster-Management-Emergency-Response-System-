package com.relief.disaster.dto.resource;

import com.relief.disaster.entity.enums.ResourceCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class ResourceDtos {

    private ResourceDtos() {
    }

    public record CreateResourceRequest(
            @NotBlank(message = "Resource name is required")
            @Size(max = 150, message = "Resource name must be at most 150 characters")
            String name,

            @NotNull(message = "Category is required")
            ResourceCategory category,

            @NotBlank(message = "Unit is required")
            @Size(max = 40, message = "Unit must be at most 40 characters")
            String unit,

            @NotBlank(message = "Warehouse location is required")
            @Size(max = 150, message = "Warehouse location must be at most 150 characters")
            String warehouseLocation,

            @Min(value = 1, message = "Initial stock must be at least 1")
            @Max(value = 10000000, message = "Initial stock must be at most 10000000")
            int initialStock
    ) {
    }

    public record RestockResourceRequest(
            @Min(value = 1, message = "Restock quantity must be at least 1")
            @Max(value = 10000000, message = "Restock quantity must be at most 10000000")
            int quantity
    ) {
    }

    public record AllocateResourceRequest(
            @NotNull(message = "Resource ID is required")
            @Positive(message = "Resource ID must be positive")
            Long resourceId,

            @NotNull(message = "Shelter ID is required")
            @Positive(message = "Shelter ID must be positive")
            Long shelterId,

            @Min(value = 1, message = "Allocation quantity must be at least 1")
            @Max(value = 10000000, message = "Allocation quantity must be at most 10000000")
            int quantity,

            Boolean prePositioned,

            @Size(max = 500, message = "Notes must be at most 500 characters")
            String notes
    ) {
    }

    public record ResourceResponse(
            Long id,
            String name,
            ResourceCategory category,
            String unit,
            String warehouseLocation,
            int initialStock,
            int availableStock,
            double stockPercent,
            boolean lowStock,
            boolean lowStockAlertSent,
            Instant updatedAt
    ) {
    }

    public record ResourceAllocationResponse(
            Long id,
            Long resourceId,
            String resourceName,
            ResourceCategory category,
            String unit,
            Long shelterId,
            String shelterName,
            int quantity,
            boolean prePositioned,
            String notes,
            String allocatedByEmail,
            Instant allocatedAt
    ) {
    }
}
