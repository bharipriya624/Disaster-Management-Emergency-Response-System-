package com.relief.disaster.service;

import com.relief.disaster.dto.rescue.RescueDtos.CreateRescueTeamRequest;
import com.relief.disaster.dto.rescue.RescueDtos.DispatchRescueRequest;
import com.relief.disaster.dto.rescue.RescueDtos.RescueMissionResponse;
import com.relief.disaster.dto.rescue.RescueDtos.RescueTeamResponse;
import com.relief.disaster.dto.rescue.RescueDtos.UpdateMissionStatusRequest;
import com.relief.disaster.entity.DistressRequest;
import com.relief.disaster.entity.RescueMission;
import com.relief.disaster.entity.RescueTeam;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.DistressStatus;
import com.relief.disaster.entity.enums.MissionStatus;
import com.relief.disaster.entity.enums.NotificationType;
import com.relief.disaster.entity.enums.RescueTeamStatus;
import com.relief.disaster.entity.enums.Role;
import com.relief.disaster.exception.BusinessRuleException;
import com.relief.disaster.exception.DuplicateResourceException;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.DistressRequestRepository;
import com.relief.disaster.repository.RescueMissionRepository;
import com.relief.disaster.repository.RescueTeamRepository;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.security.SecurityUtils;
import com.relief.disaster.service.audit.AuditLogService;
import com.relief.disaster.service.notification.NotificationDispatcher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class RescueService {

    private final RescueTeamRepository rescueTeamRepository;
    private final RescueMissionRepository rescueMissionRepository;
    private final DistressRequestRepository distressRequestRepository;
    private final UserRepository userRepository;
    private final NotificationDispatcher notificationDispatcher;
    private final AuditLogService auditLogService;

    public RescueService(
            RescueTeamRepository rescueTeamRepository,
            RescueMissionRepository rescueMissionRepository,
            DistressRequestRepository distressRequestRepository,
            UserRepository userRepository,
            NotificationDispatcher notificationDispatcher,
            AuditLogService auditLogService
    ) {
        this.rescueTeamRepository = rescueTeamRepository;
        this.rescueMissionRepository = rescueMissionRepository;
        this.distressRequestRepository = distressRequestRepository;
        this.userRepository = userRepository;
        this.notificationDispatcher = notificationDispatcher;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public RescueTeamResponse registerTeam(CreateRescueTeamRequest request) {
        String cleanName = request.name().trim();
        if (rescueTeamRepository.existsByNameIgnoreCase(cleanName)) {
            throw new DuplicateResourceException("Rescue team already exists with name '" + cleanName + "'");
        }

        User lead = null;
        if (request.leadUserId() != null) {
            lead = userRepository.findById(request.leadUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Team lead user not found with id=" + request.leadUserId()));
            if (lead.getRole() != Role.RESCUE_LEAD) {
                throw new BusinessRuleException("Assigned team lead user must hold RESCUE_LEAD role");
            }
        }

        RescueTeam team = new RescueTeam();
        team.setName(cleanName);
        team.setSpecialization(request.specialization().trim());
        team.setBaseZone(request.baseZone().trim());
        team.setMemberCount(request.memberCount());
        team.setTeamLead(lead);
        team.setStatus(RescueTeamStatus.AVAILABLE);

        RescueTeam saved = rescueTeamRepository.save(team);
        auditLogService.recordCurrentActor(
                "RESCUE_TEAM_REGISTERED",
                "RescueTeam",
                saved.getId(),
                "Registered rescue team %s (%s) in zone %s".formatted(saved.getName(), saved.getSpecialization(), saved.getBaseZone())
        );

        return toTeamResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<RescueTeamResponse> listTeams(RescueTeamStatus status) {
        List<RescueTeam> teams = (status != null)
                ? rescueTeamRepository.findByStatusOrderByNameAsc(status)
                : rescueTeamRepository.findAllByOrderByNameAsc();
        return teams.stream().map(this::toTeamResponse).toList();
    }

    @Transactional(readOnly = true)
    public RescueTeamResponse getTeam(Long id) {
        RescueTeam team = rescueTeamRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rescue team not found with id=" + id));
        return toTeamResponse(team);
    }

    @Transactional
    public RescueTeamResponse updateTeamStatus(Long teamId, RescueTeamStatus newStatus) {
        RescueTeam team = rescueTeamRepository.findByIdForUpdate(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Rescue team not found with id=" + teamId));
        RescueTeamStatus previous = team.getStatus();
        if (previous == RescueTeamStatus.DEPLOYED
                && (newStatus == RescueTeamStatus.AVAILABLE || newStatus == RescueTeamStatus.OFF_DUTY)
                && rescueMissionRepository.existsByRescueTeamIdAndStatusNot(teamId, MissionStatus.COMPLETED)) {
            throw new BusinessRuleException(
                    "Cannot change team '%s' to %s while it has active non-COMPLETED missions"
                            .formatted(team.getName(), newStatus)
            );
        }
        team.setStatus(newStatus);
        RescueTeam saved = rescueTeamRepository.save(team);

        auditLogService.recordCurrentActor(
                "RESCUE_TEAM_STATUS_UPDATED",
                "RescueTeam",
                saved.getId(),
                "Team %s status changed from %s to %s".formatted(saved.getName(), previous, newStatus)
        );
        return toTeamResponse(saved);
    }

    @Transactional
    public RescueMissionResponse dispatchTeam(DispatchRescueRequest request) {
        DistressRequest distress = distressRequestRepository.findByIdForUpdate(request.requestId())
                .orElseThrow(() -> new ResourceNotFoundException("Distress request not found with id=" + request.requestId()));

        if (distress.getStatus() == DistressStatus.RESOLVED) {
            throw new BusinessRuleException("Distress request #" + distress.getId() + " is already RESOLVED");
        }
        if (distress.getStatus() == DistressStatus.DISPATCHED || distress.getStatus() == DistressStatus.IN_PROGRESS) {
            throw new BusinessRuleException("Distress request #" + distress.getId() + " already has an active rescue dispatch");
        }

        RescueTeam team = rescueTeamRepository.findByIdForUpdate(request.teamId())
                .orElseThrow(() -> new ResourceNotFoundException("Rescue team not found with id=" + request.teamId()));

        if (team.getStatus() != RescueTeamStatus.AVAILABLE) {
            throw new BusinessRuleException(
                    "Rescue team '%s' is not AVAILABLE (current status: %s)".formatted(team.getName(), team.getStatus())
            );
        }

        team.setStatus(RescueTeamStatus.DEPLOYED);
        rescueTeamRepository.save(team);

        distress.setStatus(DistressStatus.DISPATCHED);
        distressRequestRepository.save(distress);

        RescueMission mission = new RescueMission();
        mission.setDistressRequest(distress);
        mission.setRescueTeam(team);
        mission.setPriority(request.priority());
        mission.setStatus(MissionStatus.ASSIGNED);
        mission.setDispatchedBy(resolveCurrentUser());

        RescueMission saved = rescueMissionRepository.save(mission);

        notificationDispatcher.dispatch(
                NotificationType.RESCUE_DISPATCH_ORDER,
                "RESCUE_LEAD",
                "Rescue Dispatch Order #" + saved.getId() + " (" + request.priority() + ")",
                "Team '%s' dispatched to '%s' for caller %s."
                        .formatted(team.getName(), distress.getLocation(), distress.getCallerName())
        );

        auditLogService.recordCurrentActor(
                "RESCUE_TEAM_DISPATCHED",
                "RescueMission",
                saved.getId(),
                "Dispatched team %s (id=%d) to distress request id=%d (%s)"
                        .formatted(team.getName(), team.getId(), distress.getId(), request.priority())
        );

        return toMissionResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<RescueMissionResponse> listMissions(MissionStatus status, Long teamId) {
        List<RescueMission> missions;
        if (teamId != null && status != null) {
            missions = rescueMissionRepository.findByRescueTeamIdAndStatusOrderByAssignedAtDesc(teamId, status);
        } else if (teamId != null) {
            missions = rescueMissionRepository.findByRescueTeamIdOrderByAssignedAtDesc(teamId);
        } else if (status != null) {
            missions = rescueMissionRepository.findByStatusOrderByAssignedAtDesc(status);
        } else {
            missions = rescueMissionRepository.findAllByOrderByAssignedAtDesc();
        }
        return missions.stream().map(this::toMissionResponse).toList();
    }

    @Transactional(readOnly = true)
    public RescueMissionResponse getMission(Long missionId) {
        RescueMission mission = rescueMissionRepository.findById(missionId)
                .orElseThrow(() -> new ResourceNotFoundException("Rescue mission not found with id=" + missionId));
        return toMissionResponse(mission);
    }

    @Transactional
    public RescueMissionResponse updateMissionStatus(Long missionId, UpdateMissionStatusRequest request) {
        RescueMission mission = rescueMissionRepository.findByIdForUpdate(missionId)
                .orElseThrow(() -> new ResourceNotFoundException("Rescue mission not found with id=" + missionId));

        MissionStatus current = mission.getStatus();
        MissionStatus target = request.status();
        validateTransition(current, target);

        mission.setStatus(target);
        if (request.rescuedCount() != null) {
            mission.setRescuedCount(request.rescuedCount());
        }
        if (request.fieldNotes() != null) {
            String trimmed = request.fieldNotes().trim();
            mission.setFieldNotes(trimmed.isEmpty() ? null : trimmed);
        }

        DistressRequest distress = mission.getDistressRequest();
        RescueTeam team = mission.getRescueTeam();

        if (target == MissionStatus.EN_ROUTE || target == MissionStatus.IN_PROGRESS) {
            distress.setStatus(DistressStatus.IN_PROGRESS);
            distressRequestRepository.save(distress);
        } else if (target == MissionStatus.COMPLETED) {
            mission.setCompletedAt(Instant.now());
            distress.setStatus(DistressStatus.RESOLVED);
            distressRequestRepository.save(distress);
            team.setStatus(RescueTeamStatus.AVAILABLE);
            rescueTeamRepository.save(team);

            notificationDispatcher.dispatch(
                    NotificationType.GENERAL_ALERT,
                    "AUTHORITY",
                    "Rescue Mission #" + mission.getId() + " Completed",
                    "Team '%s' completed mission at %s. Rescued individuals logged: %d."
                            .formatted(team.getName(), distress.getLocation(), mission.getRescuedCount())
            );
        }

        RescueMission saved = rescueMissionRepository.save(mission);
        auditLogService.recordCurrentActor(
                "RESCUE_MISSION_STATUS_UPDATED",
                "RescueMission",
                saved.getId(),
                "Mission #%d transitioned %s -> %s (rescued=%d)".formatted(saved.getId(), current, target, saved.getRescuedCount())
        );

        return toMissionResponse(saved);
    }

    private void validateTransition(MissionStatus current, MissionStatus target) {
        if (current == MissionStatus.COMPLETED) {
            throw new BusinessRuleException("Completed rescue mission cannot be modified");
        }
        if (target.ordinal() < current.ordinal()) {
            throw new BusinessRuleException(
                    "Invalid mission status transition from %s to %s".formatted(current, target)
            );
        }
    }

    private User resolveCurrentUser() {
        return SecurityUtils.currentPrincipal()
                .flatMap(p -> userRepository.findById(p.getId()))
                .orElse(null);
    }

    private RescueTeamResponse toTeamResponse(RescueTeam t) {
        User lead = t.getTeamLead();
        return new RescueTeamResponse(
                t.getId(),
                t.getName(),
                t.getSpecialization(),
                t.getBaseZone(),
                t.getMemberCount(),
                lead != null ? lead.getId() : null,
                lead != null ? lead.getEmail() : null,
                t.getStatus(),
                t.getCreatedAt()
        );
    }

    private RescueMissionResponse toMissionResponse(RescueMission m) {
        DistressRequest d = m.getDistressRequest();
        RescueTeam t = m.getRescueTeam();
        User dispatcher = m.getDispatchedBy();
        return new RescueMissionResponse(
                m.getId(),
                d.getId(),
                d.getLocation(),
                d.getCallerName(),
                t.getId(),
                t.getName(),
                m.getPriority(),
                m.getStatus(),
                m.getRescuedCount(),
                m.getFieldNotes(),
                dispatcher != null ? dispatcher.getEmail() : null,
                m.getAssignedAt(),
                m.getUpdatedAt(),
                m.getCompletedAt()
        );
    }
}
