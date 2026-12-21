package com.relief.disaster.service;

import com.relief.disaster.dto.cyclone.CycloneDtos.CycloneInsightRequest;
import com.relief.disaster.dto.cyclone.CycloneDtos.CycloneInsightResponse;
import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionRequest;
import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionResponse;
import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.DistressRequest;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.entity.enums.DistressStatus;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.CyclonePredictionRepository;
import com.relief.disaster.repository.DisasterIncidentRepository;
import com.relief.disaster.repository.DistressRequestRepository;
import com.relief.disaster.repository.ReliefResourceRepository;
import com.relief.disaster.repository.ShelterRepository;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.security.SecurityUtils;
import com.relief.disaster.service.ai.CycloneAnalysisInput;
import com.relief.disaster.service.ai.CycloneForecastResult;
import com.relief.disaster.service.ai.IAIService;
import com.relief.disaster.service.ai.OperationalContextSnapshot;
import com.relief.disaster.service.audit.AuditLogService;
import com.relief.disaster.service.rules.EmergencyRuleEngine;
import com.relief.disaster.service.weather.IWeatherDataService;
import com.relief.disaster.service.weather.WeatherSnapshot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class CyclonePredictionService {

    private final IAIService aiService;
    private final IWeatherDataService weatherDataService;
    private final CyclonePredictionRepository predictionRepository;
    private final DisasterIncidentRepository incidentRepository;
    private final DistressRequestRepository distressRequestRepository;
    private final ShelterRepository shelterRepository;
    private final ReliefResourceRepository resourceRepository;
    private final UserRepository userRepository;
    private final EmergencyRuleEngine ruleEngine;
    private final AuditLogService auditLogService;
    private final int cycloneWarningThresholdPercent;

    public CyclonePredictionService(
            IAIService aiService,
            IWeatherDataService weatherDataService,
            CyclonePredictionRepository predictionRepository,
            DisasterIncidentRepository incidentRepository,
            DistressRequestRepository distressRequestRepository,
            ShelterRepository shelterRepository,
            ReliefResourceRepository resourceRepository,
            UserRepository userRepository,
            EmergencyRuleEngine ruleEngine,
            AuditLogService auditLogService,
            @Value("${app.rules.cyclone-warning-threshold-percent:75}") int cycloneWarningThresholdPercent
    ) {
        this.aiService = aiService;
        this.weatherDataService = weatherDataService;
        this.predictionRepository = predictionRepository;
        this.incidentRepository = incidentRepository;
        this.distressRequestRepository = distressRequestRepository;
        this.shelterRepository = shelterRepository;
        this.resourceRepository = resourceRepository;
        this.userRepository = userRepository;
        this.ruleEngine = ruleEngine;
        this.auditLogService = auditLogService;
        this.cycloneWarningThresholdPercent = cycloneWarningThresholdPercent;
    }

    @Transactional
    public CyclonePredictionResponse predictCyclone(CyclonePredictionRequest request) {
        boolean fetchLive = Boolean.TRUE.equals(request.fetchLiveWeather());
        WeatherSnapshot weather = weatherDataService.resolveWeatherMetrics(
                request.region().trim(),
                request.seaSurfaceTempC(),
                request.atmosphericPressureHpa(),
                request.windSpeedKmph(),
                request.humidityPercent(),
                fetchLive
        );

        CycloneForecastResult forecast = aiService.predictCyclone(new CycloneAnalysisInput(
                weather.region(),
                weather.seaSurfaceTempC(),
                weather.atmosphericPressureHpa(),
                weather.windSpeedKmph(),
                weather.humidityPercent(),
                request.forecastHorizonDays(),
                weather.source()
        ));

        CyclonePrediction entity = new CyclonePrediction();
        entity.setRegion(weather.region());
        entity.setSeaSurfaceTempC(weather.seaSurfaceTempC());
        entity.setAtmosphericPressureHpa(weather.atmosphericPressureHpa());
        entity.setWindSpeedKmph(weather.windSpeedKmph());
        entity.setHumidityPercent(weather.humidityPercent());
        entity.setForecastHorizonDays(request.forecastHorizonDays());
        entity.setCycloneProbabilityPercent(forecast.cycloneProbabilityPercent());
        entity.setPredictedSeverity(forecast.predictedSeverity());
        entity.setEstimatedLandfallWindow(forecast.estimatedLandfallWindow());
        entity.setProjectedImpactZonesList(forecast.projectedImpactZones());
        entity.setRiskSummary(forecast.riskSummary());
        entity.setRecommendedShelterBeds(forecast.recommendedShelterBeds());
        entity.setRecommendedFoodPackets(forecast.recommendedFoodPackets());
        entity.setRecommendedWaterLiters(forecast.recommendedWaterLiters());
        entity.setRecommendedMedicalKits(forecast.recommendedMedicalKits());
        entity.setAiProviderUsed(forecast.aiProviderUsed());
        entity.setActive(true);
        entity.setCreatedBy(resolveCurrentUser());

        CyclonePrediction saved = predictionRepository.save(entity);
        boolean earlyWarningTriggered = ruleEngine.applyCycloneEarlyWarningRule(saved);

        auditLogService.recordCurrentActor(
                "CYCLONE_PREDICTION_GENERATED",
                "CyclonePrediction",
                saved.getId(),
                "Region=%s, probability=%d%%, severity=%s, provider=%s, earlyWarning=%s"
                        .formatted(saved.getRegion(), saved.getCycloneProbabilityPercent(),
                                saved.getPredictedSeverity(), saved.getAiProviderUsed(), earlyWarningTriggered)
        );

        return toResponse(saved, earlyWarningTriggered);
    }

    @Transactional(readOnly = true)
    public List<CyclonePredictionResponse> getActiveForecasts(String region) {
        List<CyclonePrediction> predictions = (region != null && !region.isBlank())
                ? predictionRepository.findByActiveTrueAndRegionContainingIgnoreCaseOrderByCreatedAtDesc(region.trim())
                : predictionRepository.findByActiveTrueOrderByCreatedAtDesc();
        return predictions.stream()
                .map(p -> toResponse(p, p.getCycloneProbabilityPercent() >= cycloneWarningThresholdPercent))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CyclonePredictionResponse> getForecastHistory() {
        return predictionRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(p -> toResponse(p, p.getCycloneProbabilityPercent() >= cycloneWarningThresholdPercent))
                .toList();
    }

    @Transactional
    public CyclonePredictionResponse deactivateForecast(Long id) {
        CyclonePrediction prediction = predictionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cyclone prediction not found with id=" + id));
        prediction.setActive(false);
        CyclonePrediction saved = predictionRepository.save(prediction);
        auditLogService.recordCurrentActor(
                "CYCLONE_PREDICTION_DEACTIVATED",
                "CyclonePrediction",
                saved.getId(),
                "Deactivated forecast for region " + saved.getRegion()
        );
        return toResponse(saved, saved.getCycloneProbabilityPercent() >= cycloneWarningThresholdPercent);
    }

    @Transactional(readOnly = true)
    public CycloneInsightResponse generateOperationalInsight(CycloneInsightRequest request) {
        List<CyclonePrediction> activeForecasts = predictionRepository.findByActiveTrueOrderByCreatedAtDesc();
        List<DisasterIncident> activeIncidents = incidentRepository.findByStatusOrderByCreatedAtDesc(DisasterStatus.ACTIVE);
        List<DistressRequest> pendingDistress = distressRequestRepository.findByStatus(DistressStatus.PENDING);
        List<Shelter> shelters = shelterRepository.findAllByOrderByNameAsc();
        List<ReliefResource> resources = resourceRepository.findAllByOrderByNameAsc();

        OperationalContextSnapshot snapshot = new OperationalContextSnapshot(
                activeForecasts,
                activeIncidents,
                pendingDistress,
                shelters,
                resources
        );
        String answer = aiService.answerOperationalInsight(request.question().trim(), snapshot);

        return new CycloneInsightResponse(
                request.question().trim(),
                answer,
                aiService.getProviderName(),
                activeForecasts.size(),
                activeIncidents.size(),
                Instant.now()
        );
    }

    private User resolveCurrentUser() {
        return SecurityUtils.currentPrincipal()
                .flatMap(p -> userRepository.findById(p.getId()))
                .orElse(null);
    }

    private CyclonePredictionResponse toResponse(CyclonePrediction p, boolean earlyWarningTriggered) {
        return new CyclonePredictionResponse(
                p.getId(),
                p.getRegion(),
                p.getSeaSurfaceTempC(),
                p.getAtmosphericPressureHpa(),
                p.getWindSpeedKmph(),
                p.getHumidityPercent(),
                p.getForecastHorizonDays(),
                p.getCycloneProbabilityPercent(),
                p.getPredictedSeverity(),
                p.getEstimatedLandfallWindow(),
                p.getProjectedImpactZonesList(),
                p.getRiskSummary(),
                p.getRecommendedShelterBeds(),
                p.getRecommendedFoodPackets(),
                p.getRecommendedWaterLiters(),
                p.getRecommendedMedicalKits(),
                p.getAiProviderUsed(),
                earlyWarningTriggered,
                p.isActive(),
                p.getCreatedAt()
        );
    }
}
