package com.relief.disaster.service;

import com.relief.disaster.dto.disaster.DisasterDtos.CreateDistressRequest;
import com.relief.disaster.dto.disaster.DisasterDtos.DistressResponse;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.DistressRequest;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.DistressStatus;
import com.relief.disaster.entity.enums.NotificationType;
import com.relief.disaster.entity.enums.Role;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.DisasterIncidentRepository;
import com.relief.disaster.repository.DistressRequestRepository;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.security.AppUserPrincipal;
import com.relief.disaster.security.SecurityUtils;
import com.relief.disaster.service.audit.AuditLogService;
import com.relief.disaster.service.notification.NotificationDispatcher;
import com.relief.disaster.service.rules.EmergencyRuleEngine;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Service
public class DistressRequestService {

    private final DistressRequestRepository distressRequestRepository;
    private final DisasterIncidentRepository disasterIncidentRepository;
    private final UserRepository userRepository;
    private final EmergencyRuleEngine ruleEngine;
    private final NotificationDispatcher notificationDispatcher;
    private final AuditLogService auditLogService;

    public DistressRequestService(
            DistressRequestRepository distressRequestRepository,
            DisasterIncidentRepository disasterIncidentRepository,
            UserRepository userRepository,
            EmergencyRuleEngine ruleEngine,
            NotificationDispatcher notificationDispatcher,
            AuditLogService auditLogService
    ) {
        this.distressRequestRepository = distressRequestRepository;
        this.disasterIncidentRepository = disasterIncidentRepository;
        this.userRepository = userRepository;
        this.ruleEngine = ruleEngine;
        this.notificationDispatcher = notificationDispatcher;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public DistressResponse submitDistressRequest(CreateDistressRequest request) {
        DisasterIncident linkedIncident = null;
        if (request.disasterIncidentId() != null) {
            linkedIncident = disasterIncidentRepository.findById(request.disasterIncidentId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Disaster incident not found with id=" + request.disasterIncidentId()));
        }

        String cleanLocation = request.location().trim();
        boolean immediate = ruleEngine.shouldFlagImmediateDistress(request.urgency(), cleanLocation, linkedIncident);
        String normalizedPhone = (request.contactPhone() != null && !request.contactPhone().isBlank())
                ? request.contactPhone().trim()
                : null;

        DistressRequest entity = new DistressRequest();
        entity.setDisasterIncident(linkedIncident);
        entity.setReporter(resolveCurrentUser());
        entity.setCallerName(request.callerName().trim());
        entity.setContactPhone(normalizedPhone);
        entity.setLocation(cleanLocation);
        entity.setDescription(request.description().trim());
        entity.setUrgency(request.urgency());
        entity.setFlaggedImmediate(immediate);
        entity.setStatus(DistressStatus.PENDING);

        DistressRequest saved = distressRequestRepository.save(entity);

        if (immediate) {
            notificationDispatcher.dispatch(
                    NotificationType.CRITICAL_DISASTER_ALERT,
                    "RESCUE_LEAD",
                    "Immediate Distress Request #" + saved.getId(),
                    "Caller %s at %s requires immediate dispatch (%s): %s"
                            .formatted(saved.getCallerName(), saved.getLocation(), saved.getUrgency(), saved.getDescription())
            );
        }

        auditLogService.recordCurrentActor(
                "DISTRESS_REQUEST_SUBMITTED",
                "DistressRequest",
                saved.getId(),
                "Location=%s, urgency=%s, flaggedImmediate=%s"
                        .formatted(saved.getLocation(), saved.getUrgency(), saved.isFlaggedImmediate())
        );

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<DistressResponse> listRequests(DistressStatus status, Boolean flaggedImmediate, String location) {
        List<DistressRequest> base = (status != null)
                ? distressRequestRepository.findByStatusOrderByFlaggedImmediateDescCreatedAtDesc(status)
                : distressRequestRepository.findAllByOrderByFlaggedImmediateDescCreatedAtDesc();

        return base.stream()
                .filter(r -> flaggedImmediate == null || r.isFlaggedImmediate() == flaggedImmediate)
                .filter(r -> location == null || location.isBlank()
                        || r.getLocation().toLowerCase(Locale.ROOT).contains(location.trim().toLowerCase(Locale.ROOT)))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DistressResponse> listPending() {
        return distressRequestRepository
                .findByStatusOrderByFlaggedImmediateDescCreatedAtDesc(DistressStatus.PENDING)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DistressResponse> listMyRequests(Long principalId) {
        return distressRequestRepository.findByReporterIdOrderByCreatedAtDesc(principalId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public DistressResponse getRequest(Long id) {
        DistressRequest request = findOrThrow(id);
        enforceReadAccess(request);
        return toResponse(request);
    }

    @Transactional
    public DistressResponse updateStatus(Long id, DistressStatus newStatus) {
        DistressRequest request = findOrThrow(id);
        DistressStatus previous = request.getStatus();
        request.setStatus(newStatus);
        DistressRequest saved = distressRequestRepository.save(request);

        auditLogService.recordCurrentActor(
                "DISTRESS_STATUS_UPDATED",
                "DistressRequest",
                saved.getId(),
                "Updated distress status from %s to %s".formatted(previous, newStatus)
        );

        return toResponse(saved);
    }

    private void enforceReadAccess(DistressRequest request) {
        Optional<AppUserPrincipal> principalOpt = SecurityUtils.currentPrincipal();
        if (principalOpt.isPresent()) {
            AppUserPrincipal principal = principalOpt.get();
            if (principal.getRole() == Role.CITIZEN) {
                User reporter = request.getReporter();
                if (reporter == null || !Objects.equals(reporter.getId(), principal.getId())) {
                    throw new AccessDeniedException("Citizens can only access their own distress requests");
                }
            }
            return;
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            boolean isCitizen = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_CITIZEN".equals(a.getAuthority()));
            boolean isOperationalStaff = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_AUTHORITY".equals(a.getAuthority())
                            || "ROLE_RESCUE_LEAD".equals(a.getAuthority())
                            || "ROLE_COORDINATOR".equals(a.getAuthority()));
            if (isCitizen && !isOperationalStaff) {
                User reporter = request.getReporter();
                if (reporter == null || !reporter.getEmail().equalsIgnoreCase(auth.getName())) {
                    throw new AccessDeniedException("Citizens can only access their own distress requests");
                }
            }
        }
    }

    private DistressRequest findOrThrow(Long id) {
        return distressRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Distress request not found with id=" + id));
    }

    private User resolveCurrentUser() {
        return SecurityUtils.currentPrincipal()
                .flatMap(p -> userRepository.findById(p.getId()))
                .orElse(null);
    }

    private DistressResponse toResponse(DistressRequest r) {
        DisasterIncident incident = r.getDisasterIncident();
        User reporter = r.getReporter();
        return new DistressResponse(
                r.getId(),
                incident != null ? incident.getId() : null,
                incident != null ? incident.getTitle() : null,
                r.getCallerName(),
                r.getContactPhone(),
                r.getLocation(),
                r.getDescription(),
                r.getUrgency(),
                r.isFlaggedImmediate(),
                r.getStatus(),
                reporter != null ? reporter.getEmail() : null,
                r.getCreatedAt()
        );
    }
}
