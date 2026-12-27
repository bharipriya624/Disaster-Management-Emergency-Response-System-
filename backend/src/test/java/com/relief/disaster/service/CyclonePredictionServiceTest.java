package com.relief.disaster.service;

import com.relief.disaster.dto.cyclone.CycloneDtos.CycloneInsightRequest;
import com.relief.disaster.dto.cyclone.CycloneDtos.CycloneInsightResponse;
import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionRequest;
import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionResponse;
import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.exception.BusinessRuleException;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.CyclonePredictionRepository;
import com.relief.disaster.repository.DisasterIncidentRepository;
import com.relief.disaster.repository.DistressRequestRepository;
import com.relief.disaster.repository.ReliefResourceRepository;
import com.relief.disaster.repository.ShelterRepository;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.service.ai.CycloneAnalysisInput;
import com.relief.disaster.service.ai.CycloneForecastResult;
import com.relief.disaster.service.ai.IAIService;
import com.relief.disaster.service.ai.OperationalContextSnapshot;
import com.relief.disaster.service.audit.AuditLogService;
import com.relief.disaster.service.rules.EmergencyRuleEngine;
import com.relief.disaster.service.weather.IWeatherDataService;
import com.relief.disaster.service.weather.WeatherSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CyclonePredictionServiceTest {

    @Mock
    private IAIService aiService;
    @Mock
    private IWeatherDataService weatherDataService;
    @Mock
    private CyclonePredictionRepository predictionRepository;
    @Mock
    private DisasterIncidentRepository incidentRepository;
    @Mock
    private DistressRequestRepository distressRequestRepository;
    @Mock
    private ShelterRepository shelterRepository;
    @Mock
    private ReliefResourceRepository resourceRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EmergencyRuleEngine ruleEngine;
    @Mock
    private AuditLogService auditLogService;

    private CyclonePredictionService service;

    @BeforeEach
    void setUp() {
        service = new CyclonePredictionService(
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
                75
        );
    }

    @Test
    void orchestratesWeatherAiRuleEngineAndAuditLog() {
        when(weatherDataService.resolveWeatherMetrics(anyString(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(new WeatherSnapshot("East Coast", 29.8, 982, 115, 88, "MANUAL_INPUT"));

        when(aiService.predictCyclone(any(CycloneAnalysisInput.class)))
                .thenReturn(new CycloneForecastResult(
                        84,
                        "SEVERE_CYCLONIC_STORM",
                        "2026-12-23 to 2026-12-24",
                        List.of("Ward 14 - East Coast", "Harbor Sector 3"),
                        "High cyclone probability within 72 hours.",
                        350,
                        1050,
                        2100,
                        120,
                        "MOCK_AI"
                ));

        when(predictionRepository.save(any(CyclonePrediction.class))).thenAnswer(inv -> {
            CyclonePrediction entity = inv.getArgument(0);
            entity.setId(301L);
            return entity;
        });
        when(ruleEngine.applyCycloneEarlyWarningRule(any(CyclonePrediction.class))).thenReturn(true);

        CyclonePredictionResponse response = service.predictCyclone(new CyclonePredictionRequest(
                "East Coast",
                29.8,
                982.0,
                115.0,
                88.0,
                5,
                false
        ));

        assertThat(response.predictionId()).isEqualTo(301L);
        assertThat(response.cycloneProbabilityPercent()).isEqualTo(84);
        assertThat(response.earlyWarningTriggered()).isTrue();
        assertThat(response.projectedImpactZones()).containsExactly("Ward 14 - East Coast", "Harbor Sector 3");

        verify(ruleEngine).applyCycloneEarlyWarningRule(any(CyclonePrediction.class));
        verify(auditLogService).recordCurrentActor(anyString(), anyString(), any(), anyString());
    }

    @Test
    void getForecastReturnsPredictionOrThrowsWhenMissing() {
        CyclonePrediction entity = samplePrediction(11L, "Bay of Bengal", 80, true);
        when(predictionRepository.findById(11L)).thenReturn(Optional.of(entity));
        when(predictionRepository.findById(999L)).thenReturn(Optional.empty());

        CyclonePredictionResponse found = service.getForecast(11L);
        assertThat(found.predictionId()).isEqualTo(11L);
        assertThat(found.region()).isEqualTo("Bay of Bengal");
        assertThat(found.earlyWarningTriggered()).isTrue();

        assertThatThrownBy(() -> service.getForecast(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");
    }

    @Test
    void getActiveForecastsAndHistoryDelegateAndMapCorrectly() {
        CyclonePrediction activeEast = samplePrediction(1L, "East Coast", 78, true);
        CyclonePrediction inactiveWest = samplePrediction(2L, "West Coast", 45, false);

        when(predictionRepository.findByActiveTrueOrderByCreatedAtDesc()).thenReturn(List.of(activeEast));
        when(predictionRepository.findByActiveTrueAndRegionContainingIgnoreCaseOrderByCreatedAtDesc("East"))
                .thenReturn(List.of(activeEast));
        when(predictionRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(activeEast, inactiveWest));

        assertThat(service.getActiveForecasts(null)).hasSize(1);
        assertThat(service.getActiveForecasts("   ")).hasSize(1);
        assertThat(service.getActiveForecasts(" East ")).extracting(CyclonePredictionResponse::region)
                .containsExactly("East Coast");
        assertThat(service.getForecastHistory()).hasSize(2);
    }

    @Test
    void deactivateForecastMarksInactiveAndAudits() {
        CyclonePrediction active = samplePrediction(55L, "East Coast", 82, true);
        when(predictionRepository.findById(55L)).thenReturn(Optional.of(active));
        when(predictionRepository.save(any(CyclonePrediction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(predictionRepository.findById(77L)).thenReturn(Optional.empty());

        CyclonePredictionResponse response = service.deactivateForecast(55L);
        assertThat(response.active()).isFalse();
        verify(auditLogService).recordCurrentActor(
                eq("CYCLONE_PREDICTION_DEACTIVATED"),
                eq("CyclonePrediction"),
                eq(55L),
                anyString()
        );

        assertThatThrownBy(() -> service.deactivateForecast(77L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void generateOperationalInsightReportsActualFallbackProviderUsed() {
        CyclonePrediction pred = samplePrediction(10L, "East Coast", 88, true);
        DisasterIncident incident = new DisasterIncident();
        incident.setId(5L);

        when(predictionRepository.findByActiveTrueOrderByCreatedAtDesc()).thenReturn(List.of(pred));
        when(incidentRepository.findByStatusOrderByCreatedAtDesc(DisasterStatus.ACTIVE)).thenReturn(List.of(incident));
        when(distressRequestRepository.findByStatus(any())).thenReturn(List.of());
        when(shelterRepository.findAllByOrderByNameAsc()).thenReturn(List.of());
        when(resourceRepository.findAllByOrderByNameAsc()).thenReturn(List.of());

        when(aiService.answerOperationalInsightWithMetadata(eq("Risk summary?"), any(OperationalContextSnapshot.class)))
                .thenReturn(new IAIService.InsightAnswer("Fallback insight response", "GROQ_LLAMA"));

        CycloneInsightResponse response = service.generateOperationalInsight(new CycloneInsightRequest("  Risk summary?  "));

        assertThat(response.question()).isEqualTo("Risk summary?");
        assertThat(response.answer()).isEqualTo("Fallback insight response");
        assertThat(response.aiProviderUsed()).isEqualTo("GROQ_LLAMA");
        assertThat(response.activeForecastCount()).isEqualTo(1);
        assertThat(response.activeIncidentCount()).isEqualTo(1);
    }

    @Test
    void runScheduledCoastalScanSkipsWhenActiveHighRiskForecastExistsWithinHorizon() {
        CyclonePrediction activeHighRisk = samplePrediction(70L, "East Coast - Bay of Bengal", 85, true);
        activeHighRisk.setForecastHorizonDays(5);
        activeHighRisk.setCreatedAt(Instant.now().minus(1, ChronoUnit.DAYS));

        when(predictionRepository.findByActiveTrueAndRegionContainingIgnoreCaseOrderByCreatedAtDesc("East Coast - Bay of Bengal"))
                .thenReturn(List.of(activeHighRisk));

        CyclonePredictionResponse response = service.runScheduledCoastalScan("  East Coast - Bay of Bengal ");

        assertThat(response.predictionId()).isEqualTo(70L);
        assertThat(response.cycloneProbabilityPercent()).isEqualTo(85);
        verifyNoInteractions(weatherDataService, aiService);
        verify(predictionRepository, never()).save(any());
    }

    @Test
    void runScheduledCoastalScanReplacesPriorActiveForecastAndRejectsBlankRegion() {
        assertThatThrownBy(() -> service.runScheduledCoastalScan("  "))
                .isInstanceOf(BusinessRuleException.class);

        CyclonePrediction priorLowRisk = samplePrediction(60L, "East Coast", 40, true);
        priorLowRisk.setCreatedAt(Instant.now().minus(2, ChronoUnit.DAYS));

        when(predictionRepository.findByActiveTrueAndRegionContainingIgnoreCaseOrderByCreatedAtDesc("East Coast"))
                .thenReturn(List.of(priorLowRisk));
        when(weatherDataService.resolveWeatherMetrics(eq("East Coast"), any(), any(), any(), any(), eq(true)))
                .thenReturn(new WeatherSnapshot("East Coast", 29.0, 990.0, 95.0, 84.0, "OPENWEATHERMAP_API"));
        when(aiService.predictCyclone(any(CycloneAnalysisInput.class)))
                .thenReturn(new CycloneForecastResult(
                        79, "SEVERE_CYCLONIC_STORM", "2026-12-26 to 2026-12-27",
                        List.of("East Coast - Coastal Belt"), "High wind alert",
                        300, 900, 1800, 105, "HEURISTIC_METEOROLOGICAL_ENGINE"
                ));
        when(predictionRepository.save(any(CyclonePrediction.class))).thenAnswer(inv -> {
            CyclonePrediction p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(61L);
            }
            return p;
        });
        when(ruleEngine.applyCycloneEarlyWarningRule(any(CyclonePrediction.class))).thenReturn(true);

        CyclonePredictionResponse scanned = service.runScheduledCoastalScan("East Coast");

        assertThat(priorLowRisk.isActive()).isFalse();
        assertThat(scanned.predictionId()).isEqualTo(61L);
        assertThat(scanned.earlyWarningTriggered()).isTrue();
        assertThat(scanned.active()).isTrue();
        verify(auditLogService).recordCurrentActor(eq("CYCLONE_SCHEDULED_SCAN"), eq("CyclonePrediction"), eq(61L), anyString());
    }

    private static CyclonePrediction samplePrediction(Long id, String region, int probability, boolean active) {
        CyclonePrediction p = new CyclonePrediction();
        p.setId(id);
        p.setRegion(region);
        p.setSeaSurfaceTempC(29.0);
        p.setAtmosphericPressureHpa(985.0);
        p.setWindSpeedKmph(110.0);
        p.setHumidityPercent(85.0);
        p.setForecastHorizonDays(5);
        p.setCycloneProbabilityPercent(probability);
        p.setPredictedSeverity(probability >= 75 ? "SEVERE_CYCLONIC_STORM" : "TROPICAL_DEPRESSION");
        p.setEstimatedLandfallWindow("2026-12-24 to 2026-12-25");
        p.setProjectedImpactZonesList(List.of(region + " - Coastal Belt"));
        p.setRiskSummary("Summary");
        p.setRecommendedShelterBeds(300);
        p.setRecommendedFoodPackets(900);
        p.setRecommendedWaterLiters(1800);
        p.setRecommendedMedicalKits(105);
        p.setAiProviderUsed("HEURISTIC_METEOROLOGICAL_ENGINE");
        p.setEarlyWarningTriggered(probability >= 75);
        p.setActive(active);
        p.setCreatedAt(Instant.now());
        return p;
    }
}
