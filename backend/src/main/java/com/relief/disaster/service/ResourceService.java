package com.relief.disaster.service;

import com.relief.disaster.dto.resource.ResourceDtos.AllocateResourceRequest;
import com.relief.disaster.dto.resource.ResourceDtos.CreateResourceRequest;
import com.relief.disaster.dto.resource.ResourceDtos.ResourceAllocationResponse;
import com.relief.disaster.dto.resource.ResourceDtos.ResourceResponse;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.ResourceAllocation;
import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.ResourceCategory;
import com.relief.disaster.entity.enums.ShelterStatus;
import com.relief.disaster.exception.BusinessRuleException;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.ReliefResourceRepository;
import com.relief.disaster.repository.ResourceAllocationRepository;
import com.relief.disaster.repository.ShelterRepository;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.security.SecurityUtils;
import com.relief.disaster.service.audit.AuditLogService;
import com.relief.disaster.service.rules.EmergencyRuleEngine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ResourceService {

    private final ReliefResourceRepository resourceRepository;
    private final ResourceAllocationRepository allocationRepository;
    private final ShelterRepository shelterRepository;
    private final UserRepository userRepository;
    private final EmergencyRuleEngine ruleEngine;
    private final AuditLogService auditLogService;

    public ResourceService(
            ReliefResourceRepository resourceRepository,
            ResourceAllocationRepository allocationRepository,
            ShelterRepository shelterRepository,
            UserRepository userRepository,
            EmergencyRuleEngine ruleEngine,
            AuditLogService auditLogService
    ) {
        this.resourceRepository = resourceRepository;
        this.allocationRepository = allocationRepository;
        this.shelterRepository = shelterRepository;
        this.userRepository = userRepository;
        this.ruleEngine = ruleEngine;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public ResourceResponse createResource(CreateResourceRequest request) {
        ReliefResource resource = new ReliefResource();
        resource.setName(request.name().trim());
        resource.setCategory(request.category());
        resource.setUnit(request.unit().trim());
        resource.setWarehouseLocation(request.warehouseLocation().trim());
        resource.setInitialStock(request.initialStock());
        resource.setAvailableStock(request.initialStock());
        resource.setLowStockAlertSent(false);

        ReliefResource saved = resourceRepository.save(resource);
        auditLogService.recordCurrentActor(
                "RESOURCE_ADDED",
                "ReliefResource",
                saved.getId(),
                "Added %d %s of %s (%s) at %s"
                        .formatted(saved.getInitialStock(), saved.getUnit(), saved.getName(),
                                saved.getCategory(), saved.getWarehouseLocation())
        );
        return toResourceResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ResourceResponse> listResources(ResourceCategory category, Boolean lowStockOnly) {
        List<ReliefResource> resources = (category != null)
                ? resourceRepository.findByCategoryOrderByNameAsc(category)
                : resourceRepository.findAllByOrderByNameAsc();

        return resources.stream()
                .map(this::toResourceResponse)
                .filter(r -> !Boolean.TRUE.equals(lowStockOnly) || r.lowStock())
                .toList();
    }

    @Transactional(readOnly = true)
    public ResourceResponse getResource(Long id) {
        ReliefResource resource = resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Relief resource not found with id=" + id));
        return toResourceResponse(resource);
    }

    @Transactional
    public ResourceResponse restockResource(Long id, int quantity) {
        if (quantity <= 0) {
            throw new BusinessRuleException("Restock quantity must be greater than zero");
        }
        ReliefResource resource = resourceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Relief resource not found with id=" + id));

        int updatedAvailable;
        try {
            updatedAvailable = Math.addExact(resource.getAvailableStock(), quantity);
        } catch (ArithmeticException ex) {
            throw new BusinessRuleException("Stock overflow");
        }

        resource.setAvailableStock(updatedAvailable);
        if (resource.getInitialStock() <= 0 || updatedAvailable > resource.getInitialStock()) {
            resource.setInitialStock(updatedAvailable);
        }
        double stockPercent = calculateStockPercent(updatedAvailable, resource.getInitialStock());
        if (stockPercent >= 20.0) {
            resource.setLowStockAlertSent(false);
        }

        ReliefResource saved = resourceRepository.save(resource);
        auditLogService.recordCurrentActor(
                "RESOURCE_RESTOCKED",
                "ReliefResource",
                saved.getId(),
                "Restocked +%d %s for %s (new available=%d/%d)"
                        .formatted(quantity, saved.getUnit(), saved.getName(), saved.getAvailableStock(), saved.getInitialStock())
        );
        return toResourceResponse(saved);
    }

    @Transactional
    public ResourceAllocationResponse allocateResource(AllocateResourceRequest request) {
        ReliefResource resource = resourceRepository.findByIdForUpdate(request.resourceId())
                .orElseThrow(() -> new ResourceNotFoundException("Relief resource not found with id=" + request.resourceId()));

        Shelter shelter = shelterRepository.findById(request.shelterId())
                .orElseThrow(() -> new ResourceNotFoundException("Shelter not found with id=" + request.shelterId()));

        if (shelter.getStatus() == ShelterStatus.CLOSED) {
            throw new BusinessRuleException(
                    "Cannot allocate resources to shelter '%s' because it is CLOSED".formatted(shelter.getName())
            );
        }

        ruleEngine.validateResourceAllocation(resource, request.quantity());

        resource.setAvailableStock(resource.getAvailableStock() - request.quantity());
        boolean lowStockTriggered = ruleEngine.evaluateLowStockAndNotify(resource);
        resourceRepository.save(resource);

        ResourceAllocation allocation = new ResourceAllocation();
        allocation.setResource(resource);
        allocation.setShelter(shelter);
        allocation.setQuantity(request.quantity());
        allocation.setPrePositioned(Boolean.TRUE.equals(request.prePositioned()));
        allocation.setNotes(request.notes() != null ? request.notes().trim() : null);
        allocation.setAllocatedBy(resolveCurrentUser());

        ResourceAllocation saved = allocationRepository.save(allocation);

        auditLogService.recordCurrentActor(
                "RESOURCE_ALLOCATED",
                "ResourceAllocation",
                saved.getId(),
                "Allocated %d %s of %s to shelter '%s' (remaining=%d, lowStockTriggered=%s)"
                        .formatted(saved.getQuantity(), resource.getUnit(), resource.getName(),
                                shelter.getName(), resource.getAvailableStock(), lowStockTriggered)
        );

        return toAllocationResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ResourceAllocationResponse> listAllocations(Long shelterId) {
        List<ResourceAllocation> list = (shelterId != null)
                ? allocationRepository.findByShelterIdOrderByAllocatedAtDesc(shelterId)
                : allocationRepository.findAllByOrderByAllocatedAtDesc();
        return list.stream().map(this::toAllocationResponse).toList();
    }

    private User resolveCurrentUser() {
        return SecurityUtils.currentPrincipal()
                .flatMap(p -> userRepository.findById(p.getId()))
                .orElse(null);
    }

    private ResourceResponse toResourceResponse(ReliefResource r) {
        double stockPercent = calculateStockPercent(r.getAvailableStock(), r.getInitialStock());
        boolean lowStock = r.getInitialStock() > 0 && stockPercent < 20.0;
        return new ResourceResponse(
                r.getId(),
                r.getName(),
                r.getCategory(),
                r.getUnit(),
                r.getWarehouseLocation(),
                r.getInitialStock(),
                r.getAvailableStock(),
                stockPercent,
                lowStock,
                r.isLowStockAlertSent(),
                r.getUpdatedAt()
        );
    }

    private static double calculateStockPercent(int availableStock, int initialStock) {
        if (initialStock <= 0) {
            return 0.0;
        }
        return Math.round((availableStock * 1000.0) / initialStock) / 10.0;
    }

    private ResourceAllocationResponse toAllocationResponse(ResourceAllocation a) {
        ReliefResource r = a.getResource();
        Shelter s = a.getShelter();
        User actor = a.getAllocatedBy();
        return new ResourceAllocationResponse(
                a.getId(),
                r.getId(),
                r.getName(),
                r.getCategory(),
                r.getUnit(),
                s.getId(),
                s.getName(),
                a.getQuantity(),
                a.isPrePositioned(),
                a.getNotes(),
                actor != null ? actor.getEmail() : null,
                a.getAllocatedAt()
        );
    }
}
