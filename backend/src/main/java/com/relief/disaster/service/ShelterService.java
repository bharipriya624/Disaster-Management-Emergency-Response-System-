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
        Shelter shelter = shelterRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shelter not found with id=" + id));
        if ((status == ShelterStatus.OPEN || status == ShelterStatus.PRE_OPENED)
                && shelter.getCurrentOccupancy() >= shelter.getMaxCapacity()) {
            throw new BusinessRuleException(
                    "Cannot mark shelter %s while occupancy is at 100%% (%d/%d)"
                            .formatted(status, shelter.getCurrentOccupancy(), shelter.getMaxCapacity())
            );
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
        evacuee.setCheckedOut(false);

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
        List<Evacuee> evacuees = (urgency != null)
                ? evacueeRepository.findByUrgencyOrderByCheckedInAtDesc(urgency)
                : evacueeRepository.findAllByOrderByCheckedInAtDesc();
        return evacuees.stream()
                .map(this::toEvacueeResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public EvacueeResponse getEvacuee(Long evacueeId) {
        Evacuee evacuee = evacueeRepository.findById(evacueeId)
                .orElseThrow(() -> new ResourceNotFoundException("Evacuee not found with id=" + evacueeId));
        return toEvacueeResponse(evacuee);
    }

    @Transactional
    public EvacueeResponse updateEvacueeTreatment(Long evacueeId, UpdateEvacueeTreatmentRequest request) {
        Evacuee evacuee = evacueeRepository.findByIdForUpdate(evacueeId)
                .orElseThrow(() -> new ResourceNotFoundException("Evacuee not found with id=" + evacueeId));

        TreatmentStatus previous = evacuee.getTreatmentStatus();
        evacuee.setTreatmentStatus(request.treatmentStatus());
        if (request.assignedMedicalNote() != null) {
            String trimmed = request.assignedMedicalNote().trim();
            evacuee.setAssignedMedicalNote(trimmed.isEmpty() ? null : trimmed);
        }

        if (request.treatmentStatus() == TreatmentStatus.DISCHARGED && !evacuee.isCheckedOut()) {
            performCheckout(evacuee);
        }

        Evacuee saved = evacueeRepository.save(evacuee);
        auditLogService.recordCurrentActor(
                "EVACUEE_TREATMENT_UPDATED",
                "Evacuee",
                saved.getId(),
                "Updated medical status for '%s' from %s to %s (checkedOut=%s)"
                        .formatted(saved.getFullName(), previous, saved.getTreatmentStatus(), saved.isCheckedOut())
        );

        return toEvacueeResponse(saved);
    }

    @Transactional
    public EvacueeResponse checkoutEvacuee(Long evacueeId) {
        Evacuee evacuee = evacueeRepository.findByIdForUpdate(evacueeId)
                .orElseThrow(() -> new ResourceNotFoundException("Evacuee not found with id=" + evacueeId));

        if (evacuee.isCheckedOut()) {
            throw new BusinessRuleException("Evacuee '" + evacuee.getFullName() + "' is already checked out");
        }

        Shelter shelter = performCheckout(evacuee);
        Evacuee saved = evacueeRepository.save(evacuee);

        auditLogService.recordCurrentActor(
                "EVACUEE_CHECKED_OUT",
                "Evacuee",
                saved.getId(),
                "Checked out '%s' from shelter '%s' (%d/%d beds)"
                        .formatted(saved.getFullName(), shelter.getName(),
                                shelter.getCurrentOccupancy(), shelter.getMaxCapacity())
        );

        return toEvacueeResponse(saved);
    }

    private Shelter performCheckout(Evacuee evacuee) {
        evacuee.setCheckedOut(true);

        Shelter shelter = shelterRepository.findByIdForUpdate(evacuee.getShelter().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Shelter not found with id=" + evacuee.getShelter().getId()));

        if (shelter.getCurrentOccupancy() > 0) {
            shelter.setCurrentOccupancy(shelter.getCurrentOccupancy() - 1);
        }

        double occupancyPercent = calculateOccupancyPercent(shelter);
        if (occupancyPercent < 85.0) {
            shelter.setNearCapacityAlertSent(false);
        }

        if (shelter.getStatus() == ShelterStatus.FULL
                && shelter.getCurrentOccupancy() < shelter.getMaxCapacity()) {
            shelter.setStatus(ShelterStatus.OPEN);
        }

        return shelterRepository.save(shelter);
    }

    private ShelterResponse toShelterResponse(Shelter s) {
        int available = Math.max(0, s.getMaxCapacity() - s.getCurrentOccupancy());
        double occupancyPercent = calculateOccupancyPercent(s);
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

    private static double calculateOccupancyPercent(Shelter s) {
        return s.getMaxCapacity() > 0
                ? Math.round((s.getCurrentOccupancy() * 1000.0) / s.getMaxCapacity()) / 10.0
                : 0.0;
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
                e.isCheckedOut(),
                e.getCheckedInAt(),
                e.getUpdatedAt()
        );
    }
}
