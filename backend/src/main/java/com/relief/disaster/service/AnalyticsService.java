package com.relief.disaster.service;

import com.relief.disaster.dto.analytics.OperationalAnalyticsResponse;
import com.relief.disaster.entity.CyclonePrediction;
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
import java.time.Instant;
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

        long completedMissions = rescueMissionRepository.countByStatus(MissionStatus.COMPLETED);
        List<Object[]> completedTimings = rescueMissionRepository.findMissionTimestampsByStatus(MissionStatus.COMPLETED);
        double avgResponseMinutes = completedTimings.stream()
                .mapToDouble(row -> Duration.between((Instant) row[0], (Instant) row[1]).toSeconds() / 60.0)
                .average()
                .orElse(0.0);
        avgResponseMinutes = Math.round(avgResponseMinutes * 10.0) / 10.0;

        long totalShelters = shelterRepository.count();
        long totalCapacity = shelterRepository.sumMaxCapacity();
        long totalOccupancy = shelterRepository.sumCurrentOccupancy();
        double overallOccupancyPercent = totalCapacity > 0
                ? Math.round((totalOccupancy * 1000.0) / totalCapacity) / 10.0
                : 0.0;
        long nearFullShelters = shelterRepository.countNearFullShelters();

        long totalEvacuees = evacueeRepository.count();
        long urgentMedical = evacueeRepository.countByCheckedOutFalseAndTreatmentStatusNotAndUrgencyIn(
                TreatmentStatus.DISCHARGED,
                List.of(UrgencyLevel.HIGH, UrgencyLevel.CRITICAL)
        );

        long totalResources = resourceRepository.count();
        long lowStockResources = resourceRepository.countLowStockResources();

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
                totalShelters,
                totalCapacity,
                totalOccupancy,
                overallOccupancyPercent,
                nearFullShelters,
                totalEvacuees,
                urgentMedical,
                totalResources,
                lowStockResources,
                activeForecasts,
                predictions.size(),
                highRiskForecasts
        );
    }
}
