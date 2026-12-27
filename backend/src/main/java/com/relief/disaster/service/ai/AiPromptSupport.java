package com.relief.disaster.service.ai;

import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.Shelter;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class AiPromptSupport {

    static final int MAX_SEVERITY_LENGTH = 60;
    static final int MAX_LANDFALL_WINDOW_LENGTH = 120;
    static final int MAX_IMPACT_ZONES_SERIALIZED_LENGTH = 1000;
    static final int MAX_RISK_SUMMARY_LENGTH = 2000;
    static final int MAX_PROVIDER_LENGTH = 60;

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);
    private static final Pattern CODE_FENCE_PATTERN = Pattern.compile("```(?:json)?\\s*([\\s\\S]*?)\\s*```", Pattern.CASE_INSENSITIVE);

    private AiPromptSupport() {
    }

    static RestClient createRestClient(String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    static String buildCyclonePrompt(CycloneAnalysisInput input) {
        return """
                You are a meteorological cyclone risk and emergency preparedness analyst.
                Analyze the following indicators and respond ONLY with a raw JSON object (no markdown fences):
                {
                  "cycloneProbabilityPercent": <integer 0-100>,
                  "predictedSeverity": "<TROPICAL_DEPRESSION|CYCLONIC_STORM|SEVERE_CYCLONIC_STORM|VERY_SEVERE_CYCLONIC_STORM|SUPER_CYCLONIC_STORM>",
                  "estimatedLandfallWindow": "<YYYY-MM-DD to YYYY-MM-DD or hours window>",
                  "projectedImpactZones": ["<zone 1>", "<zone 2>"],
                  "riskSummary": "<concise plain-English preparedness brief>",
                  "recommendedShelterBeds": <integer>,
                  "recommendedFoodPackets": <integer>,
                  "recommendedWaterLiters": <integer>,
                  "recommendedMedicalKits": <integer>
                }

                Input metrics:
                - region: %s
                - seaSurfaceTempC: %.2f
                - atmosphericPressureHpa: %.2f
                - windSpeedKmph: %.2f
                - humidityPercent: %.2f
                - forecastHorizonDays: %d
                - weatherSource: %s
                """.formatted(
                input.region(),
                input.seaSurfaceTempC(),
                input.atmosphericPressureHpa(),
                input.windSpeedKmph(),
                input.humidityPercent(),
                input.forecastHorizonDays(),
                input.weatherSource()
        );
    }

    static String buildInsightsPrompt(String question, OperationalContextSnapshot context) {
        String forecasts = context.activePredictions().isEmpty()
                ? "None"
                : context.activePredictions().stream()
                .map(AiPromptSupport::formatPrediction)
                .collect(Collectors.joining("\n"));

        String incidents = context.activeIncidents().isEmpty()
                ? "None"
                : context.activeIncidents().stream()
                .map(AiPromptSupport::formatIncident)
                .collect(Collectors.joining("\n"));

        String shelters = context.shelters().isEmpty()
                ? "None"
                : context.shelters().stream()
                .map(AiPromptSupport::formatShelter)
                .collect(Collectors.joining("\n"));

        String resources = context.resources().isEmpty()
                ? "None"
                : context.resources().stream()
                .map(AiPromptSupport::formatResource)
                .collect(Collectors.joining("\n"));

        return """
                You are an emergency operations AI advisor. Answer the question concisely and factually using ONLY the provided operational state.

                Active Cyclone Forecasts (%d):
                %s

                Active Disaster Incidents (%d):
                %s

                Shelters (%d):
                %s

                Warehouse Resources (%d):
                %s

                Pending Distress Requests: %d

                Question: %s
                """.formatted(
                context.activePredictions().size(),
                forecasts,
                context.activeIncidents().size(),
                incidents,
                context.shelters().size(),
                shelters,
                context.resources().size(),
                resources,
                context.pendingDistressRequests().size(),
                question
        );
    }

    static CycloneForecastResult parseForecastJson(JsonMapper mapper, String rawText, String providerName) {
        String jsonPayload = extractJsonObject(rawText);
        JsonNode node = mapper.readTree(jsonPayload);

        int probability = Math.max(0, Math.min(100, node.path("cycloneProbabilityPercent").asInt(50)));
        String severity = clamp(
                nonBlankOrDefault(node.path("predictedSeverity").asString(""), "CYCLONIC_STORM"),
                MAX_SEVERITY_LENGTH
        );
        String landfallWindow = clamp(
                nonBlankOrDefault(node.path("estimatedLandfallWindow").asString(""), "Next 48-72 hours"),
                MAX_LANDFALL_WINDOW_LENGTH
        );

        List<String> zones = new ArrayList<>();
        JsonNode zonesNode = node.path("projectedImpactZones");
        int serializedLen = 0;
        if (zonesNode.isArray()) {
            for (JsonNode z : zonesNode) {
                String value = z.asString("").trim();
                if (value.isEmpty()) {
                    continue;
                }
                int separatorLen = zones.isEmpty() ? 0 : 2; // "||"
                int remaining = MAX_IMPACT_ZONES_SERIALIZED_LENGTH - serializedLen - separatorLen;
                if (remaining <= 0) {
                    break;
                }
                if (value.length() > remaining) {
                    if (zones.isEmpty()) {
                        zones.add(value.substring(0, remaining));
                    }
                    break;
                }
                zones.add(value);
                serializedLen += separatorLen + value.length();
            }
        }
        if (zones.isEmpty()) {
            zones.add("Coastal Sector 1");
        }

        String summary = clamp(
                nonBlankOrDefault(
                        node.path("riskSummary").asString(""),
                        "Elevated cyclone risk detected; monitor coastal zones and prepare shelters."
                ),
                MAX_RISK_SUMMARY_LENGTH
        );

        String safeProvider = clamp(nonBlankOrDefault(providerName, "UNKNOWN"), MAX_PROVIDER_LENGTH);

        return new CycloneForecastResult(
                probability,
                severity,
                landfallWindow,
                zones,
                summary,
                Math.max(0, node.path("recommendedShelterBeds").asInt(250)),
                Math.max(0, node.path("recommendedFoodPackets").asInt(500)),
                Math.max(0, node.path("recommendedWaterLiters").asInt(1000)),
                Math.max(0, node.path("recommendedMedicalKits").asInt(100)),
                safeProvider
        );
    }

    static String extractJsonObject(String rawText) {
        if (rawText == null) {
            return "";
        }
        String trimmed = rawText.trim();
        Matcher fenceMatcher = CODE_FENCE_PATTERN.matcher(trimmed);
        while (fenceMatcher.find()) {
            String insideFence = fenceMatcher.group(1);
            String extracted = findBalancedJsonObject(insideFence);
            if (extracted != null) {
                return extracted;
            }
        }
        String extracted = findBalancedJsonObject(trimmed);
        return extracted != null ? extracted : trimmed;
    }

    private static String findBalancedJsonObject(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        int start = -1;
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                if (start >= 0) {
                    inString = true;
                }
            } else if (c == '{') {
                if (start < 0) {
                    start = i;
                }
                depth++;
            } else if (c == '}' && start >= 0) {
                depth--;
                if (depth == 0) {
                    return text.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    private static String formatPrediction(CyclonePrediction p) {
        return "- [%s] prob=%d%%, severity=%s, window=%s, zones=%s, beds=%d, food=%d, water=%dL, medKits=%d"
                .formatted(
                        p.getRegion(),
                        p.getCycloneProbabilityPercent(),
                        p.getPredictedSeverity(),
                        p.getEstimatedLandfallWindow(),
                        String.join(", ", p.getProjectedImpactZonesList()),
                        p.getRecommendedShelterBeds(),
                        p.getRecommendedFoodPackets(),
                        p.getRecommendedWaterLiters(),
                        p.getRecommendedMedicalKits()
                );
    }

    private static String formatIncident(DisasterIncident d) {
        return "- [%s/%s] %s at %s (%s)".formatted(d.getDisasterType(), d.getSeverity(), d.getTitle(), d.getLocation(), d.getStatus());
    }

    private static String formatShelter(Shelter s) {
        return "- %s (%s): %d/%d beds occupied [%s]".formatted(s.getName(), s.getLocation(), s.getCurrentOccupancy(), s.getMaxCapacity(), s.getStatus());
    }

    private static String formatResource(ReliefResource r) {
        return "- %s (%s): %d/%d %s at %s".formatted(r.getName(), r.getCategory(), r.getAvailableStock(), r.getInitialStock(), r.getUnit(), r.getWarehouseLocation());
    }

    private static String nonBlankOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private static String clamp(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
