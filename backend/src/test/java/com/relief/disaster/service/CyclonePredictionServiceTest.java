package com.relief.disaster.service;

import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionRequest;
import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionResponse;
import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.repository.CyclonePredictionRepository;
import com.relief.disaster.repository.DisasterIncidentRepository;
import com.relief.disaster.repository.DistressRequestRepository;
import com.relief.disaster.repository.ReliefResourceRepository;
import com.relief.disaster.repository.ShelterRepository;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.service.ai.CycloneAnalysisInput;
import com.relief.disaster.service.ai.CycloneForecastResult;
import com.relief.disaster.service.ai.IAIService;
import com.relief.disaster.service.audit.AuditLogService;
import com.relief.disaster.service.rules.EmergencyRuleEngine;
import com.relief.disaster.service.weather.IWeatherDataService;
import com.relief.disaster.service.weather.WeatherSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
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
}
