package com.relief.disaster.controller;

import com.relief.disaster.dto.resource.ResourceDtos.AllocateResourceRequest;
import com.relief.disaster.dto.resource.ResourceDtos.CreateResourceRequest;
import com.relief.disaster.dto.resource.ResourceDtos.ResourceAllocationResponse;
import com.relief.disaster.dto.resource.ResourceDtos.ResourceResponse;
import com.relief.disaster.dto.resource.ResourceDtos.RestockResourceRequest;
import com.relief.disaster.entity.enums.ResourceCategory;
import com.relief.disaster.service.ResourceService;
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
@RequestMapping("/api/resources")
@Tag(name = "Relief Resource & Supply Management", description = "Warehouse inventory tracking, restocking, and atomic shelter allocations")
public class ResourceController {

    private final ResourceService resourceService;

    public ResourceController(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','AUTHORITY')")
    @Operation(summary = "Register a new relief resource in central warehouse inventory")
    public ResponseEntity<ResourceResponse> createResource(@Valid @RequestBody CreateResourceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(resourceService.createResource(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','AUTHORITY','COORDINATOR','RESCUE_LEAD')")
    @Operation(summary = "List central warehouse relief resources")
    public ResponseEntity<List<ResourceResponse>> listResources(
            @RequestParam(required = false) ResourceCategory category,
            @RequestParam(required = false) Boolean lowStockOnly
    ) {
        return ResponseEntity.ok(resourceService.listResources(category, lowStockOnly));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','AUTHORITY','COORDINATOR','RESCUE_LEAD')")
    @Operation(summary = "Get relief resource details by ID")
    public ResponseEntity<ResourceResponse> getResource(
            @PathVariable @Positive(message = "Resource ID must be positive") Long id
    ) {
        return ResponseEntity.ok(resourceService.getResource(id));
    }

    @PatchMapping("/{id}/restock")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','AUTHORITY')")
    @Operation(summary = "Add stock to an existing relief resource")
    public ResponseEntity<ResourceResponse> restockResource(
            @PathVariable @Positive(message = "Resource ID must be positive") Long id,
            @Valid @RequestBody RestockResourceRequest request
    ) {
        return ResponseEntity.ok(resourceService.restockResource(id, request.quantity()));
    }

    @PostMapping("/allocate")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','AUTHORITY')")
    @Operation(summary = "Atomically allocate relief supplies to a shelter and trigger <20% low-stock alerts")
    public ResponseEntity<ResourceAllocationResponse> allocateResource(
            @Valid @RequestBody AllocateResourceRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(resourceService.allocateResource(request));
    }

    @GetMapping("/allocations")
    @PreAuthorize("hasAnyRole('RESOURCE_MANAGER','AUTHORITY','COORDINATOR')")
    @Operation(summary = "List resource allocation history")
    public ResponseEntity<List<ResourceAllocationResponse>> listAllocations(
            @RequestParam(required = false) @Positive(message = "Shelter ID must be positive") Long shelterId
    ) {
        return ResponseEntity.ok(resourceService.listAllocations(shelterId));
    }
}
