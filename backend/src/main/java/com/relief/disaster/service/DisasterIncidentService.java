package com.relief.disaster.service;

import com.relief.disaster.dto.disaster.DisasterDtos.CreateDisasterRequest;
import com.relief.disaster.dto.disaster.DisasterDtos.DisasterResponse;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.entity.enums.NotificationType;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.DisasterIncidentRepository;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.security.SecurityUtils;
import com.relief.disaster.service.audit.AuditLogService;
import com.relief.disaster.service.notification.NotificationDispatcher;
import com.relief.disaster.service.rules.EmergencyRuleEngine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class DisasterIncidentService {

    private final DisasterIncidentRepository incidentRepository;
    private final UserRepository userRepository;
    private final EmergencyRuleEngine ruleEngine;
    private final NotificationDispatcher notificationDispatcher;
    private final AuditLogService auditLogService;

    public DisasterIncidentService(
            DisasterIncidentRepository incidentRepository,
            UserRepository userRepository,
            EmergencyRuleEngine ruleEngine,
            NotificationDispatcher notificationDispatcher,
            AuditLogService auditLogService
    ) {
        this.incidentRepository = incidentRepository;
        this.userRepository = userRepository;
        this.ruleEngine = ruleEngine;
        this.notificationDispatcher = notificationDispatcher;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public DisasterResponse reportIncident(CreateDisasterRequest request) {
        String cleanLocation = request.location().trim();
        ruleEngine.validateNoDuplicateIncident(request.disasterType(), cleanLocation);

        DisasterIncident incident = new DisasterIncident();
        incident.setTitle(request.title().trim());
        incident.setDisasterType(request.disasterType());
        incident.setLocation(cleanLocation);
        incident.setSeverity(request.severity());
        incident.setDescription(request.description().trim());
        incident.setStatus(DisasterStatus.ACTIVE);
        incident.setReportedBy(resolveCurrentUser());

        DisasterIncident saved = incidentRepository.save(incident);

        if (saved.getSeverity() == SeverityLevel.CRITICAL) {
            ruleEngine.applyCriticalIncidentRule(saved);
        } else {
            notificationDispatcher.dispatch(
                    NotificationType.GENERAL_ALERT,
                    "AUTHORITY",
                    "New Disaster Incident: " + saved.getTitle(),
                    "%s (%s) reported at %s".formatted(saved.getDisasterType(), saved.getSeverity(), saved.getLocation())
            );
        }

        auditLogService.recordCurrentActor(
                "DISASTER_REPORTED",
                "DisasterIncident",
                saved.getId(),
                "Reported %s (%s) at %s".formatted(saved.getDisasterType(), saved.getSeverity(), saved.getLocation())
        );

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<DisasterResponse> listIncidents(DisasterStatus status, SeverityLevel severity, String location) {
        List<DisasterIncident> base = (status != null)
                ? incidentRepository.findByStatusOrderByCreatedAtDesc(status)
                : incidentRepository.findAllByOrderByCreatedAtDesc();

        return base.stream()
                .filter(i -> severity == null || i.getSeverity() == severity)
                .filter(i -> location == null || location.isBlank()
                        || i.getLocation().toLowerCase(Locale.ROOT).contains(location.trim().toLowerCase(Locale.ROOT)))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public DisasterResponse getIncident(Long id) {
        return toResponse(findOrThrow(id));
    }

    @Transactional
    public DisasterResponse updateStatus(Long id, DisasterStatus newStatus) {
        DisasterIncident incident = findOrThrow(id);
        DisasterStatus previousStatus = incident.getStatus();
        incident.setStatus(newStatus);
        DisasterIncident saved = incidentRepository.save(incident);

        auditLogService.recordCurrentActor(
                "DISASTER_STATUS_UPDATED",
                "DisasterIncident",
                saved.getId(),
                "Changed status from %s to %s".formatted(previousStatus, newStatus)
        );

        return toResponse(saved);
    }

    private DisasterIncident findOrThrow(Long id) {
        return incidentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Disaster incident not found with id=" + id));
    }

    private User resolveCurrentUser() {
        return SecurityUtils.currentPrincipal()
                .flatMap(p -> userRepository.findById(p.getId()))
                .orElse(null);
    }

    private DisasterResponse toResponse(DisasterIncident incident) {
        User reporter = incident.getReportedBy();
        return new DisasterResponse(
                incident.getId(),
                incident.getTitle(),
                incident.getDisasterType(),
                incident.getLocation(),
                incident.getSeverity(),
                incident.getDescription(),
                incident.getStatus(),
                reporter != null ? reporter.getName() : null,
                reporter != null ? reporter.getEmail() : null,
                incident.getCreatedAt(),
                incident.getUpdatedAt()
        );
    }
}
