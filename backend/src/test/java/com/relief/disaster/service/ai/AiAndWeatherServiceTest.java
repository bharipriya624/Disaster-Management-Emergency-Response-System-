package com.relief.disaster.service.ai;

import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.DistressRequest;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.entity.enums.DisasterType;
import com.relief.disaster.entity.enums.ResourceCategory;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.entity.enums.ShelterStatus;
import com.relief.disaster.exception.BusinessRuleException;
import com.relief.disaster.service.weather.MeteorologicalApiService;
import com.relief.disaster.service.weather.WeatherSnapshot;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiAndWeatherServiceTest {

    @Mock
    private IAIService geminiAdapter;

    @Mock
    private IAIService groqAdapter;

    private final HeuristicCycloneAiService heuristicService = new HeuristicCycloneAiService();

    @Test
    void routingAiServiceGetProviderNameRespectsConfigurationAndFallsBackOnFailure() {
        when(geminiAdapter.isConfigured()).thenReturn(false);
        when(groqAdapter.isConfigured()).thenReturn(true);
        when(groqAdapter.getProviderName()).thenReturn("GROQ_LLAMA");

        RoutingAiService autoRouter = new RoutingAiService(geminiAdapter, groqAdapter, heuristicService, "auto");
        assertThat(autoRouter.getProviderName()).isEqualTo("GROQ_LLAMA");

        RoutingAiService heuristicRouter = new RoutingAiService(geminiAdapter, groqAdapter, heuristicService, "heuristic");
        assertThat(heuristicRouter.getProviderName()).isEqualTo("HEURISTIC_METEOROLOGICAL_ENGINE");

        // Primary configured provider fails -> falls back to secondary, then heuristic
        when(geminiAdapter.isConfigured()).thenReturn(true);
        when(geminiAdapter.getProviderName()).thenReturn("GEMINI");
        when(geminiAdapter.predictCyclone(any())).thenThrow(new RuntimeException("HTTP 503 ?key=SECRET_API_KEY"));

        CycloneForecastResult expectedGroqResult = new CycloneForecastResult(
                80, "SEVERE_CYCLONIC_STORM", "2026-12-26 to 2026-12-27",
                List.of("Zone A"), "Groq forecast", 300, 900, 1800, 100, "GROQ_LLAMA"
        );
        when(groqAdapter.predictCyclone(any())).thenReturn(expectedGroqResult);

        CycloneAnalysisInput input = new CycloneAnalysisInput("East Coast", 29.5, 985, 110, 86, 5, "MANUAL");
        CycloneForecastResult result = autoRouter.predictCyclone(input);
        assertThat(result.aiProviderUsed()).isEqualTo("GROQ_LLAMA");

        // When both Gemini and Groq fail on insight generation, providerUsed reflects heuristic fallback
        OperationalContextSnapshot snapshot = new OperationalContextSnapshot(
                List.of(), List.of(), List.of(), List.of(), List.of()
        );
        when(geminiAdapter.answerOperationalInsight(any(), any()))
                .thenThrow(new RuntimeException("Timeout ?key=GEMINI_SECRET"));
        when(groqAdapter.answerOperationalInsight(any(), any()))
                .thenThrow(new RuntimeException("Rate limit"));

        IAIService.InsightAnswer answer = autoRouter.answerOperationalInsightWithMetadata("overview status", snapshot);
        assertThat(answer.providerUsed()).isEqualTo("HEURISTIC_METEOROLOGICAL_ENGINE");
        assertThat(answer.answer()).contains("Operational snapshot:");
    }

    @Test
    void heuristicCycloneAiServiceSupportsHorizonsOneToFourteenAndMultiTopicInsights() {
        for (int horizon : List.of(1, 5, 14)) {
            CycloneForecastResult forecast = heuristicService.predictCyclone(
                    new CycloneAnalysisInput("East Coast", 30.0, 978.0, 125.0, 90.0, horizon, "MANUAL")
            );
            String[] dates = forecast.estimatedLandfallWindow().split(" to ");
            assertThat(dates).hasSize(2);
            LocalDate start = LocalDate.parse(dates[0]);
            LocalDate end = LocalDate.parse(dates[1]);
            assertThat(end).isAfter(start);
            assertThat(end).isEqualTo(LocalDate.now().plusDays(horizon));
            assertThat(forecast.cycloneProbabilityPercent()).isBetween(75, 98);
        }

        // Low risk produces TROPICAL_DEPRESSION
        CycloneForecastResult lowRisk = heuristicService.predictCyclone(
                new CycloneAnalysisInput("Calm Bay", 25.0, 1014.0, 20.0, 55.0, 2, "MANUAL")
        );
        assertThat(lowRisk.cycloneProbabilityPercent()).isLessThan(50);
        assertThat(lowRisk.predictedSeverity()).isEqualTo("TROPICAL_DEPRESSION");

        // Multi-topic insight question combines cyclone + shelter + supply + overview sections
        CyclonePrediction prediction = new CyclonePrediction();
        prediction.setRegion("East Coast - Bay of Bengal");
        prediction.setCycloneProbabilityPercent(88);
        prediction.setPredictedSeverity("SEVERE_CYCLONIC_STORM");
        prediction.setEstimatedLandfallWindow("2026-12-25 to 2026-12-26");
        prediction.setProjectedImpactZonesList(List.of("Ward 14"));
        prediction.setRecommendedShelterBeds(400);
        prediction.setRecommendedFoodPackets(1200);
        prediction.setRecommendedWaterLiters(2400);
        prediction.setRecommendedMedicalKits(140);

        DisasterIncident incident = new DisasterIncident();
        incident.setSeverity(SeverityLevel.CRITICAL);
        incident.setDisasterType(DisasterType.CYCLONE);
        incident.setStatus(DisasterStatus.ACTIVE);

        Shelter shelter = new Shelter();
        shelter.setName("Coastal School");
        shelter.setMaxCapacity(500);
        shelter.setCurrentOccupancy(50);
        shelter.setStatus(ShelterStatus.OPEN);

        ReliefResource lowResource = new ReliefResource();
        lowResource.setName("Drinking Water");
        lowResource.setCategory(ResourceCategory.WATER);
        lowResource.setInitialStock(1000);
        lowResource.setAvailableStock(150);
        lowResource.setUnit("liters");

        OperationalContextSnapshot snapshot = new OperationalContextSnapshot(
                List.of(prediction),
                List.of(incident),
                List.of(new DistressRequest()),
                List.of(shelter),
                List.of(lowResource)
        );

        String multiAnswer = heuristicService.answerOperationalInsight(
                "Give cyclone risk, shelter bed sufficiency, supply restock needs, and overall incident status overview",
                snapshot
        );
        assertThat(multiAnswer)
                .contains("Highest cyclone risk is in East Coast - Bay of Bengal")
                .contains("Current shelter capacity is SUFFICIENT (+50 surplus beds)")
                .contains("Immediate restock (<20%) needed for: Drinking Water (150/1000 liters)")
                .contains("Operational snapshot: 1 active cyclone forecast(s), 1 active disaster incident(s) (1 CRITICAL), and 1 pending distress request(s)");
    }

    @Test
    void aiPromptSupportExtractsProseWrappedJsonAndClampsFields() {
        JsonMapper mapper = JsonMapper.builder().build();
        String longSeverity = "S".repeat(100);
        String longWindow = "W".repeat(200);
        String longSummary = "R".repeat(2500);
        String longZone = "Z".repeat(600);

        String proseWrapped = """
                Sure, here is the forecast analysis {not valid json}:
                ```json
                {
                  "cycloneProbabilityPercent": 145,
                  "predictedSeverity": "%s",
                  "estimatedLandfallWindow": "%s",
                  "projectedImpactZones": ["%s", "%s"],
                  "riskSummary": "%s",
                  "recommendedShelterBeds": -10,
                  "recommendedFoodPackets": 600,
                  "recommendedWaterLiters": 1200,
                  "recommendedMedicalKits": 80
                }
                ```
                Let me know if you need more details.
                """.formatted(longSeverity, longWindow, longZone, longZone, longSummary);

        CycloneForecastResult parsed = AiPromptSupport.parseForecastJson(mapper, proseWrapped, "P".repeat(90));

        assertThat(parsed.cycloneProbabilityPercent()).isEqualTo(100);
        assertThat(parsed.predictedSeverity()).hasSize(AiPromptSupport.MAX_SEVERITY_LENGTH);
        assertThat(parsed.estimatedLandfallWindow()).hasSize(AiPromptSupport.MAX_LANDFALL_WINDOW_LENGTH);
        assertThat(parsed.riskSummary()).hasSize(AiPromptSupport.MAX_RISK_SUMMARY_LENGTH);
        assertThat(parsed.aiProviderUsed()).hasSize(AiPromptSupport.MAX_PROVIDER_LENGTH);
        assertThat(parsed.recommendedShelterBeds()).isZero();
        // Two 600-char zones joined with "||" would exceed 1000 chars -> only the first 600-char zone fits
        assertThat(parsed.projectedImpactZones()).hasSize(1);
        assertThat(String.join("||", parsed.projectedImpactZones()).length())
                .isLessThanOrEqualTo(AiPromptSupport.MAX_IMPACT_ZONES_SERIALIZED_LENGTH);

        // Brace inside JSON string value does not break balanced brace extraction
        String withInnerBraces = "Leading text {\"cycloneProbabilityPercent\": 62, \"riskSummary\": \"Alert {Sector 3}\"} trailing";
        CycloneForecastResult innerBracesResult = AiPromptSupport.parseForecastJson(mapper, withInnerBraces, "GROQ");
        assertThat(innerBracesResult.cycloneProbabilityPercent()).isEqualTo(62);
        assertThat(innerBracesResult.riskSummary()).isEqualTo("Alert {Sector 3}");
    }

    @Test
    void meteorologicalApiServicePreservesZeroWindRejectsPartialManualAndPrioritizesCompoundRegions() throws Exception {
        MeteorologicalApiService noKeyService = new MeteorologicalApiService("http://localhost:1", "");

        assertThatThrownBy(() -> noKeyService.resolveWeatherMetrics(
                "East Coast", 29.0, 990.0, null, 80.0, false
        ))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("fetchLiveWeather is false");

        assertThatThrownBy(() -> noKeyService.resolveWeatherMetrics(
                "East Coast", 29.0, null, 50.0, 80.0, true
        ))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("live weather API is unavailable");

        WeatherSnapshot manualZeroWind = noKeyService.resolveWeatherMetrics(
                "East Coast", 28.0, 1005.0, 0.0, 75.0, false
        );
        assertThat(manualZeroWind.windSpeedKmph()).isZero();
        assertThat(manualZeroWind.source()).isEqualTo("MANUAL_INPUT");

        // Local HTTP server verifies OpenWeatherMap compound region query order & 0.0 wind preservation
        List<String> requestedQueries = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/weather", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            String qValue = "";
            if (query != null) {
                for (String pair : query.split("&")) {
                    if (pair.startsWith("q=")) {
                        qValue = URLDecoder.decode(pair.substring(2), StandardCharsets.UTF_8);
                    }
                }
            }
            requestedQueries.add(qValue);

            if ("Bay of Bengal".equals(qValue)) {
                byte[] notFound = "{\"cod\":\"404\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(404, notFound.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(notFound);
                }
                return;
            }

            byte[] ok = """
                    {"main":{"temp":29.2,"pressure":998,"humidity":84},"wind":{"speed":0.0}}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, ok.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(ok);
            }
        });
        server.start();
        try {
            String baseUrl = "http://localhost:" + server.getAddress().getPort();
            MeteorologicalApiService liveService = new MeteorologicalApiService(baseUrl, "test-openweather-key");

            WeatherSnapshot live = liveService.resolveWeatherMetrics(
                    "East Coast - Bay of Bengal", null, null, null, null, true
            );
            assertThat(live.source()).isEqualTo("OPENWEATHERMAP_API");
            assertThat(live.windSpeedKmph()).isEqualTo(0.0);
            assertThat(live.seaSurfaceTempC()).isEqualTo(29.2);
            // Specific segment ("Bay of Bengal") must be queried before generic directional segment ("East Coast")
            assertThat(requestedQueries).containsExactly("Bay of Bengal", "East Coast");
        } finally {
            server.stop(0);
        }
    }
}
