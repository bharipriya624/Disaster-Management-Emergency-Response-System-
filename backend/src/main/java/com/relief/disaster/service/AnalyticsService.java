package com.relief.disaster.service;

import com.relief.disaster.dto.analytics.OperationalAnalyticsResponse;
import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.Evacuee;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.RescueMission;
import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.entity.enums.DistressStatus;
import com.relief.disaster.entity.enums.MissionStatus;
import com.relief.disaster.entity.enums.RescueTeamStatus;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.entity.enums.TreatmentStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import com.relief.disaster.repository.CyclonePredictionRepository;
import com.relief.disaster.repository.DisasterIncidentRepository;
import com.relief.disaster.repository.DistressRequestRepository;
import com.relief.disaster.repository.EvacueeRepository;
import com.relief.disaster.repository.ReliefResourceRepository;
import com.relief.disaster.repository.RescueMissionRepository;
import com.relief.disaster.repository.RescueTeamRepository;
import com.relief.disaster.repository.ShelterRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

@Service
public class AnalyticsService {

    private final DisasterIncidentRepository incidentRepository;
    private final DistressRequestRepository distressRequestRepository;
    private final RescueTeamRepository rescueTeamRepository;
    private final RescueMissionRepository rescueMissionRepository;
    private final ShelterRepository shelterRepository;
    private final EvacueeRepository evacueeRepository;
    private final ReliefResourceRepository resourceRepository;
    private final CyclonePredictionRepository predictionRepository;
    private final int cycloneThresholdPercent;

    public AnalyticsService(
            DisasterIncidentRepository incidentRepository,
            DistressRequestRepository distressRequestRepository,
            RescueTeamRepository rescueTeamRepository,
            RescueMissionRepository rescueMissionRepository,
            ShelterRepository shelterRepository,
            EvacueeRepository evacueeRepository,
            ReliefResourceRepository resourceRepository,
            CyclonePredictionRepository predictionRepository,
            @Value("${app.rules.cyclone-warning-threshold-percent:75}") int cycloneThresholdPercent
    ) {
        this.incidentRepository = incidentRepository;
        this.distressRequestRepository = distressRequestRepository;
        this.rescueTeamRepository = rescueTeamRepository;
        this.rescueMissionRepository = rescueMissionRepository;
        this.shelterRepository = shelterRepository;
        this.evacueeRepository = evacueeRepository;
        this.resourceRepository = resourceRepository;
        this.predictionRepository = predictionRepository;
        this.cycloneThresholdPercent = cycloneThresholdPercent;
    }

    @Transactional(readOnly = true)
    public OperationalAnalyticsResponse getOperationalSummary() {
        long totalIncidents = incidentRepository.count();
        long activeIncidents = incidentRepository.countByStatus(DisasterStatus.ACTIVE);
        long resolvedOrClosed = incidentRepository.countByStatus(DisasterStatus.RESOLVED)
                + incidentRepository.countByStatus(DisasterStatus.CLOSED);
        long criticalActive = incidentRepository.countBySeverityAndStatus(SeverityLevel.CRITICAL, DisasterStatus.ACTIVE);

        long pendingDistress = distressRequestRepository.countByStatus(DistressStatus.PENDING);
        long immediatePendingDistress = distressRequestRepository.countByFlaggedImmediateTrueAndStatus(DistressStatus.PENDING);

        long totalTeams = rescueTeamRepository.count();
        long availableTeams = rescueTeamRepository.countByStatus(RescueTeamStatus.AVAILABLE);
        long deployedTeams = rescueTeamRepository.countByStatus(RescueTeamStatus.DEPLOYED);

        List<RescueMission> completedMissionsList = rescueMissionRepository.findByStatus(MissionStatus.COMPLETED);
        long completedMissions = completedMissionsList.size();
        double avgResponseMinutes = completedMissionsList.stream()
                .filter(m -> m.getAssignedAt() != null && m.getCompletedAt() != null)
                .mapToDouble(m -> Duration.between(m.getAssignedAt(), m.getCompletedAt()).toSeconds() / 60.0)
                .average()
                .orElse(0.0);
        avgResponseMinutes = Math.round(avgResponseMinutes * 10.0) / 10.0;

        List<Shelter> shelters = shelterRepository.findAll();
        long totalCapacity = shelters.stream().mapToLong(Shelter::getMaxCapacity).sum();
        long totalOccupancy = shelters.stream().mapToLong(Shelter::getCurrentOccupancy).sum();
        double overallOccupancyPercent = totalCapacity > 0
                ? Math.round((totalOccupancy * 1000.0) / totalCapacity) / 10.0
                : 0.0;
        long nearFullShelters = shelters.stream()
                .filter(s -> s.getMaxCapacity() > 0 && ((s.getCurrentOccupancy() * 100.0) / s.getMaxCapacity()) >= 85.0)
                .count();

        List<Evacuee> evacuees = evacueeRepository.findAll();
        long urgentMedical = evacuees.stream()
                .filter(e -> e.getTreatmentStatus() != TreatmentStatus.DISCHARGED
                        && (e.getUrgency() == UrgencyLevel.HIGH || e.getUrgency() == UrgencyLevel.CRITICAL))
                .count();

        List<ReliefResource> resources = resourceRepository.findAll();
        long lowStockResources = resources.stream()
                .filter(r -> r.getInitialStock() > 0 && ((r.getAvailableStock() * 100.0) / r.getInitialStock()) < 20.0)
                .count();

        List<CyclonePrediction> predictions = predictionRepository.findAll();
        long activeForecasts = predictions.stream().filter(CyclonePrediction::isActive).count();
        long highRiskForecasts = predictions.stream()
                .filter(p -> p.getCycloneProbabilityPercent() >= cycloneThresholdPercent)
                .count();

        return new OperationalAnalyticsResponse(
                totalIncidents,
                activeIncidents,
                resolvedOrClosed,
                criticalActive,
                pendingDistress,
                immediatePendingDistress,
                totalTeams,
                availableTeams,
                deployedTeams,
                completedMissions,
                avgResponseMinutes,
                shelters.size(),
                totalCapacity,
                totalOccupancy,
                overallOccupancyPercent,
                nearFullShelters,
                evacuees.size(),
                urgentMedical,
                resources.size(),
                lowStockResources,
                activeForecasts,
                predictions.size(),
                highRiskForecasts
        );
    }
}
