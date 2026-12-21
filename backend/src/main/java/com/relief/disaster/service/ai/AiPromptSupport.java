package com.relief.disaster.service.ai;

import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.Shelter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

final class AiPromptSupport {

    private AiPromptSupport() {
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
        String cleaned = stripMarkdownFences(rawText);
        JsonNode node = mapper.readTree(cleaned);

        int probability = Math.max(0, Math.min(100, node.path("cycloneProbabilityPercent").asInt(50)));
        String severity = nonBlankOrDefault(node.path("predictedSeverity").asString(""), "CYCLONIC_STORM");
        String landfallWindow = nonBlankOrDefault(node.path("estimatedLandfallWindow").asString(""), "Next 48-72 hours");

        List<String> zones = new ArrayList<>();
        JsonNode zonesNode = node.path("projectedImpactZones");
        if (zonesNode.isArray()) {
            for (JsonNode z : zonesNode) {
                String value = z.asString("").trim();
                if (!value.isEmpty()) {
                    zones.add(value);
                }
            }
        }
        if (zones.isEmpty()) {
            zones.add("Coastal Sector 1");
        }

        String summary = nonBlankOrDefault(
                node.path("riskSummary").asString(""),
                "Elevated cyclone risk detected; monitor coastal zones and prepare shelters."
        );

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
                providerName
        );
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

    private static String stripMarkdownFences(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private static String nonBlankOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }
}
