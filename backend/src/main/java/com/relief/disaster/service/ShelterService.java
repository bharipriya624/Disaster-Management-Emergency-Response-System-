package com.relief.disaster.service;

import com.relief.disaster.dto.shelter.ShelterDtos.CreateShelterRequest;
import com.relief.disaster.dto.shelter.ShelterDtos.EvacueeResponse;
import com.relief.disaster.dto.shelter.ShelterDtos.RegisterEvacueeRequest;
import com.relief.disaster.dto.shelter.ShelterDtos.ShelterResponse;
import com.relief.disaster.dto.shelter.ShelterDtos.UpdateEvacueeTreatmentRequest;
import com.relief.disaster.entity.Evacuee;
import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.enums.ShelterStatus;
import com.relief.disaster.entity.enums.TreatmentStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import com.relief.disaster.exception.BusinessRuleException;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.EvacueeRepository;
import com.relief.disaster.repository.ShelterRepository;
import com.relief.disaster.service.audit.AuditLogService;
import com.relief.disaster.service.rules.EmergencyRuleEngine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class ShelterService {

    private final ShelterRepository shelterRepository;
    private final EvacueeRepository evacueeRepository;
    private final EmergencyRuleEngine ruleEngine;
    private final AuditLogService auditLogService;

    public ShelterService(
            ShelterRepository shelterRepository,
            EvacueeRepository evacueeRepository,
            EmergencyRuleEngine ruleEngine,
            AuditLogService auditLogService
    ) {
        this.shelterRepository = shelterRepository;
        this.evacueeRepository = evacueeRepository;
        this.ruleEngine = ruleEngine;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public ShelterResponse createShelter(CreateShelterRequest request) {
        Shelter shelter = new Shelter();
        shelter.setName(request.name().trim());
        shelter.setLocation(request.location().trim());
        shelter.setMaxCapacity(request.maxCapacity());
        shelter.setCurrentOccupancy(0);
        shelter.setContactPerson(request.contactPerson().trim());
        shelter.setStatus(request.status() != null ? request.status() : ShelterStatus.OPEN);

        Shelter saved = shelterRepository.save(shelter);
        auditLogService.recordCurrentActor(
                "SHELTER_CREATED",
                "Shelter",
                saved.getId(),
                "Created shelter '%s' at %s (maxCapacity=%d, status=%s)"
                        .formatted(saved.getName(), saved.getLocation(), saved.getMaxCapacity(), saved.getStatus())
        );

        return toShelterResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ShelterResponse> listShelters(ShelterStatus status, String location) {
        List<Shelter> shelters = (status != null)
                ? shelterRepository.findByStatusOrderByNameAsc(status)
                : shelterRepository.findAllByOrderByNameAsc();

        return shelters.stream()
                .filter(s -> location == null || location.isBlank()
                        || s.getLocation().toLowerCase(Locale.ROOT).contains(location.trim().toLowerCase(Locale.ROOT)))
                .map(this::toShelterResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShelterResponse getShelter(Long id) {
        Shelter shelter = shelterRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shelter not found with id=" + id));
        return toShelterResponse(shelter);
    }

    @Transactional
    public ShelterResponse updateShelterStatus(Long id, ShelterStatus status) {
        Shelter shelter = shelterRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shelter not found with id=" + id));
        if (status != ShelterStatus.FULL && shelter.getCurrentOccupancy() >= shelter.getMaxCapacity() && status == ShelterStatus.OPEN) {
            throw new BusinessRuleException("Cannot mark shelter OPEN while occupancy is at 100%");
        }
        ShelterStatus previous = shelter.getStatus();
        shelter.setStatus(status);
        Shelter saved = shelterRepository.save(shelter);

        auditLogService.recordCurrentActor(
                "SHELTER_STATUS_UPDATED",
                "Shelter",
                saved.getId(),
                "Shelter '%s' status changed from %s to %s".formatted(saved.getName(), previous, status)
        );
        return toShelterResponse(saved);
    }

    @Transactional
    public EvacueeResponse registerEvacuee(Long shelterId, RegisterEvacueeRequest request) {
        Shelter shelter = shelterRepository.findByIdForUpdate(shelterId)
                .orElseThrow(() -> new ResourceNotFoundException("Shelter not found with id=" + shelterId));

        ruleEngine.validateShelterCheckIn(shelter);

        shelter.setCurrentOccupancy(shelter.getCurrentOccupancy() + 1);
        if (shelter.getStatus() == ShelterStatus.PRE_OPENED) {
            shelter.setStatus(ShelterStatus.OPEN);
        }
        boolean capacityAlertTriggered = ruleEngine.evaluateShelterCapacityAfterCheckIn(shelter);
        shelterRepository.save(shelter);

        Evacuee evacuee = new Evacuee();
        evacuee.setShelter(shelter);
        evacuee.setFullName(request.fullName().trim());
        evacuee.setAge(request.age());
        evacuee.setFamilyGroup(request.familyGroup() != null ? request.familyGroup().trim() : null);
        evacuee.setMedicalNeed(request.medicalNeed() != null ? request.medicalNeed().trim() : null);
        evacuee.setUrgency(request.urgency());
        evacuee.setTreatmentStatus(TreatmentStatus.WAITING);

        Evacuee saved = evacueeRepository.save(evacuee);

        auditLogService.recordCurrentActor(
                "EVACUEE_REGISTERED",
                "Evacuee",
                saved.getId(),
                "Checked in '%s' at shelter '%s' (%d/%d beds, capacityAlert=%s)"
                        .formatted(saved.getFullName(), shelter.getName(),
                                shelter.getCurrentOccupancy(), shelter.getMaxCapacity(), capacityAlertTriggered)
        );

        return toEvacueeResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<EvacueeResponse> listEvacueesByShelter(Long shelterId) {
        if (!shelterRepository.existsById(shelterId)) {
            throw new ResourceNotFoundException("Shelter not found with id=" + shelterId);
        }
        return evacueeRepository.findByShelterIdOrderByCheckedInAtDesc(shelterId).stream()
                .map(this::toEvacueeResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EvacueeResponse> listAllEvacuees(UrgencyLevel urgency) {
        return evacueeRepository.findAllByOrderByCheckedInAtDesc().stream()
                .filter(e -> urgency == null || e.getUrgency() == urgency)
                .map(this::toEvacueeResponse)
                .toList();
    }

    @Transactional
    public EvacueeResponse updateEvacueeTreatment(Long evacueeId, UpdateEvacueeTreatmentRequest request) {
        Evacuee evacuee = evacueeRepository.findById(evacueeId)
                .orElseThrow(() -> new ResourceNotFoundException("Evacuee not found with id=" + evacueeId));

        TreatmentStatus previous = evacuee.getTreatmentStatus();
        evacuee.setTreatmentStatus(request.treatmentStatus());
        if (request.assignedMedicalNote() != null) {
            evacuee.setAssignedMedicalNote(request.assignedMedicalNote().trim());
        }

        Evacuee saved = evacueeRepository.save(evacuee);
        auditLogService.recordCurrentActor(
                "EVACUEE_TREATMENT_UPDATED",
                "Evacuee",
                saved.getId(),
                "Updated medical status for '%s' from %s to %s"
                        .formatted(saved.getFullName(), previous, saved.getTreatmentStatus())
        );

        return toEvacueeResponse(saved);
    }

    private ShelterResponse toShelterResponse(Shelter s) {
        int available = Math.max(0, s.getMaxCapacity() - s.getCurrentOccupancy());
        double occupancyPercent = s.getMaxCapacity() > 0
                ? Math.round((s.getCurrentOccupancy() * 1000.0) / s.getMaxCapacity()) / 10.0
                : 0.0;
        return new ShelterResponse(
                s.getId(),
                s.getName(),
                s.getLocation(),
                s.getMaxCapacity(),
                s.getCurrentOccupancy(),
                available,
                occupancyPercent,
                occupancyPercent >= 85.0,
                s.getContactPerson(),
                s.getStatus(),
                s.getCreatedAt()
        );
    }

    private EvacueeResponse toEvacueeResponse(Evacuee e) {
        Shelter s = e.getShelter();
        return new EvacueeResponse(
                e.getId(),
                s.getId(),
                s.getName(),
                e.getFullName(),
                e.getAge(),
                e.getFamilyGroup(),
                e.getMedicalNeed(),
                e.getUrgency(),
                e.getTreatmentStatus(),
                e.getAssignedMedicalNote(),
                e.getCheckedInAt(),
                e.getUpdatedAt()
        );
    }
}
