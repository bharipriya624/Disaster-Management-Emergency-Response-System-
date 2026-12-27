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
import com.relief.disaster.exception.BusinessRuleException;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

@Service
public class CyclonePredictionService {

    private static final int DEFAULT_SCAN_HORIZON_DAYS = 5;
    private static final double BASELINE_SST_C = 28.5;
    private static final double BASELINE_PRESSURE_HPA = 1004.0;
    private static final double BASELINE_WIND_KMPH = 55.0;
    private static final double BASELINE_HUMIDITY_PERCENT = 78.0;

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
    private final TransactionTemplate writeTxTemplate;
    private final TransactionTemplate readTxTemplate;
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
            int cycloneWarningThresholdPercent
    ) {
        this(
                aiService,
                weatherDataService,
                predictionRepository,
                incidentRepository,
                distressRequestRepository,
                shelterRepository,
                resourceRepository,
                userRepository,
                ruleEngine,
                auditLogService,
                null,
                cycloneWarningThresholdPercent
        );
    }

    @Autowired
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
            TransactionTemplate transactionTemplate,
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
        this.writeTxTemplate = transactionTemplate;
        if (transactionTemplate != null && transactionTemplate.getTransactionManager() != null) {
            TransactionTemplate readOnly = new TransactionTemplate(transactionTemplate.getTransactionManager());
            readOnly.setReadOnly(true);
            this.readTxTemplate = readOnly;
        } else {
            this.readTxTemplate = transactionTemplate;
        }
        this.cycloneWarningThresholdPercent = cycloneWarningThresholdPercent;
    }

    public CyclonePredictionResponse predictCyclone(CyclonePredictionRequest request) {
        String cleanRegion = request.region().trim();
        boolean fetchLive = Boolean.TRUE.equals(request.fetchLiveWeather());

        WeatherSnapshot weather = weatherDataService.resolveWeatherMetrics(
                cleanRegion,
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

        return persistForecast(weather, request.forecastHorizonDays(), forecast, false, "CYCLONE_PREDICTION_GENERATED");
    }

    public CyclonePredictionResponse runScheduledCoastalScan(String region) {
        if (region == null || region.isBlank()) {
            throw new BusinessRuleException("Region is required for scheduled coastal scan");
        }
        String cleanRegion = region.trim();

        Optional<CyclonePredictionResponse> existingHighRisk = executeRead(() ->
                findActiveHighRiskWithinHorizon(cleanRegion).map(this::toResponse));
        if (existingHighRisk.isPresent()) {
            return existingHighRisk.get();
        }

        WeatherSnapshot weather = weatherDataService.resolveWeatherMetrics(
                cleanRegion,
                BASELINE_SST_C,
                BASELINE_PRESSURE_HPA,
                BASELINE_WIND_KMPH,
                BASELINE_HUMIDITY_PERCENT,
                true
        );

        CycloneForecastResult forecast = aiService.predictCyclone(new CycloneAnalysisInput(
                weather.region(),
                weather.seaSurfaceTempC(),
                weather.atmosphericPressureHpa(),
                weather.windSpeedKmph(),
                weather.humidityPercent(),
                DEFAULT_SCAN_HORIZON_DAYS,
                weather.source()
        ));

        return persistForecast(weather, DEFAULT_SCAN_HORIZON_DAYS, forecast, true, "CYCLONE_SCHEDULED_SCAN");
    }

    @Transactional(readOnly = true)
    public List<CyclonePredictionResponse> getActiveForecasts(String region) {
        List<CyclonePrediction> predictions = (region != null && !region.isBlank())
                ? predictionRepository.findByActiveTrueAndRegionContainingIgnoreCaseOrderByCreatedAtDesc(region.trim())
                : predictionRepository.findByActiveTrueOrderByCreatedAtDesc();
        return predictions.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CyclonePredictionResponse> getForecastHistory() {
        return predictionRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CyclonePredictionResponse getForecast(Long id) {
        CyclonePrediction prediction = predictionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cyclone prediction not found with id=" + id));
        return toResponse(prediction);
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
        return toResponse(saved);
    }

    public CycloneInsightResponse generateOperationalInsight(CycloneInsightRequest request) {
        String question = request.question().trim();
        OperationalContextSnapshot snapshot = executeRead(() -> {
            List<CyclonePrediction> activeForecasts = List.copyOf(predictionRepository.findByActiveTrueOrderByCreatedAtDesc());
            List<DisasterIncident> activeIncidents = List.copyOf(incidentRepository.findByStatusOrderByCreatedAtDesc(DisasterStatus.ACTIVE));
            List<DistressRequest> pendingDistress = List.copyOf(distressRequestRepository.findByStatus(DistressStatus.PENDING));
            List<Shelter> shelters = List.copyOf(shelterRepository.findAllByOrderByNameAsc());
            List<ReliefResource> resources = List.copyOf(resourceRepository.findAllByOrderByNameAsc());
            return new OperationalContextSnapshot(
                    activeForecasts,
                    activeIncidents,
                    pendingDistress,
                    shelters,
                    resources
            );
        });

        IAIService.InsightAnswer insight = aiService.answerOperationalInsightWithMetadata(question, snapshot);
        if (insight == null || insight.answer() == null) {
            insight = new IAIService.InsightAnswer(
                    aiService.answerOperationalInsight(question, snapshot),
                    aiService.getProviderName()
            );
        }

        return new CycloneInsightResponse(
                question,
                insight.answer(),
                insight.providerUsed(),
                snapshot.activePredictions().size(),
                snapshot.activeIncidents().size(),
                Instant.now()
        );
    }

    private CyclonePredictionResponse persistForecast(
            WeatherSnapshot weather,
            int horizonDays,
            CycloneForecastResult forecast,
            boolean replaceActiveForRegion,
            String auditAction
    ) {
        return executeWrite(() -> {
            String cleanRegion = clamp(weather.region(), 180);
            if (replaceActiveForRegion) {
                Optional<CyclonePrediction> existingHighRisk = findActiveHighRiskWithinHorizon(cleanRegion);
                if (existingHighRisk.isPresent()) {
                    return toResponse(existingHighRisk.get());
                }
                List<CyclonePrediction> priorActive = predictionRepository
                        .findByActiveTrueAndRegionContainingIgnoreCaseOrderByCreatedAtDesc(cleanRegion)
                        .stream()
                        .filter(p -> p.getRegion() != null && p.getRegion().equalsIgnoreCase(cleanRegion))
                        .toList();
                for (CyclonePrediction prior : priorActive) {
                    prior.setActive(false);
                    predictionRepository.save(prior);
                }
            }

            CyclonePrediction entity = new CyclonePrediction();
            entity.setRegion(cleanRegion);
            entity.setSeaSurfaceTempC(weather.seaSurfaceTempC());
            entity.setAtmosphericPressureHpa(weather.atmosphericPressureHpa());
            entity.setWindSpeedKmph(weather.windSpeedKmph());
            entity.setHumidityPercent(weather.humidityPercent());
            entity.setForecastHorizonDays(horizonDays);
            entity.setCycloneProbabilityPercent(forecast.cycloneProbabilityPercent());
            entity.setPredictedSeverity(clamp(forecast.predictedSeverity(), 60));
            entity.setEstimatedLandfallWindow(clamp(forecast.estimatedLandfallWindow(), 120));
            entity.setProjectedImpactZonesList(forecast.projectedImpactZones());
            entity.setRiskSummary(clamp(forecast.riskSummary(), 2000));
            entity.setRecommendedShelterBeds(forecast.recommendedShelterBeds());
            entity.setRecommendedFoodPackets(forecast.recommendedFoodPackets());
            entity.setRecommendedWaterLiters(forecast.recommendedWaterLiters());
            entity.setRecommendedMedicalKits(forecast.recommendedMedicalKits());
            entity.setAiProviderUsed(clamp(forecast.aiProviderUsed(), 60));
            entity.setActive(true);
            entity.setCreatedBy(resolveCurrentUser());

            CyclonePrediction saved = predictionRepository.save(entity);
            boolean earlyWarningTriggered = ruleEngine.applyCycloneEarlyWarningRule(saved);
            if (saved.isEarlyWarningTriggered() != earlyWarningTriggered) {
                saved.setEarlyWarningTriggered(earlyWarningTriggered);
                saved = predictionRepository.save(saved);
            }

            auditLogService.recordCurrentActor(
                    auditAction,
                    "CyclonePrediction",
                    saved.getId(),
                    "Region=%s, probability=%d%%, severity=%s, provider=%s, earlyWarning=%s"
                            .formatted(saved.getRegion(), saved.getCycloneProbabilityPercent(),
                                    saved.getPredictedSeverity(), saved.getAiProviderUsed(), saved.isEarlyWarningTriggered())
            );

            return toResponse(saved);
        });
    }

    private Optional<CyclonePrediction> findActiveHighRiskWithinHorizon(String cleanRegion) {
        Instant now = Instant.now();
        return predictionRepository
                .findByActiveTrueAndRegionContainingIgnoreCaseOrderByCreatedAtDesc(cleanRegion)
                .stream()
                .filter(p -> p.getRegion() != null && p.getRegion().equalsIgnoreCase(cleanRegion))
                .filter(p -> p.getCycloneProbabilityPercent() >= cycloneWarningThresholdPercent)
                .filter(p -> p.getCreatedAt() == null
                        || p.getCreatedAt().plus(Math.max(1, p.getForecastHorizonDays()), ChronoUnit.DAYS).isAfter(now))
                .findFirst();
    }

    private <T> T executeWrite(Supplier<T> action) {
        if (writeTxTemplate == null) {
            return action.get();
        }
        return writeTxTemplate.execute(status -> action.get());
    }

    private <T> T executeRead(Supplier<T> action) {
        if (readTxTemplate == null) {
            return action.get();
        }
        return readTxTemplate.execute(status -> action.get());
    }

    private User resolveCurrentUser() {
        return SecurityUtils.currentPrincipal()
                .flatMap(p -> userRepository.findById(p.getId()))
                .orElse(null);
    }

    private CyclonePredictionResponse toResponse(CyclonePrediction p) {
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
                p.isEarlyWarningTriggered(),
                p.isActive(),
                p.getCreatedAt()
        );
    }

    private static String clamp(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
