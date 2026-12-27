package com.relief.disaster.service.ai;

import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.entity.enums.ShelterStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@Qualifier("heuristicAiService")
public class HeuristicCycloneAiService implements IAIService {

    private static final String PROVIDER = "HEURISTIC_METEOROLOGICAL_ENGINE";

    @Override
    public String getProviderName() {
        return PROVIDER;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public CycloneForecastResult predictCyclone(CycloneAnalysisInput input) {
        int probability = computeProbability(input);
        String severity = classifySeverity(input.windSpeedKmph(), probability);

        LocalDate today = LocalDate.now();
        int horizonDays = Math.max(1, Math.min(input.forecastHorizonDays(), 14));
        LocalDate startDate = today.plusDays(horizonDays - 1L);
        LocalDate endDate = today.plusDays(horizonDays);
        String landfallWindow = startDate + " to " + endDate;

        List<String> impactZones = deriveImpactZones(input.region());

        double severityFactor = Math.max(0.35, probability / 100.0);
        int beds = (int) Math.round(350 * severityFactor + input.windSpeedKmph() * 1.4);
        int foodPackets = beds * 3;
        int waterLiters = beds * 6;
        int medicalKits = Math.max(30, (int) Math.round(beds * 0.35));

        int leadHours = Math.max(24, horizonDays * 24);
        String summary = "%d%% probability of %s in %s within %d hours. Recommend pre-opening coastal shelters (%d beds) and staging %d food packets, %dL water, and %d medical kits."
                .formatted(probability, severity, input.region(), leadHours, beds, foodPackets, waterLiters, medicalKits);

        return new CycloneForecastResult(
                probability,
                severity,
                landfallWindow,
                impactZones,
                summary,
                beds,
                foodPackets,
                waterLiters,
                medicalKits,
                PROVIDER
        );
    }

    @Override
    public String answerOperationalInsight(String question, OperationalContextSnapshot context) {
        List<CyclonePrediction> predictions = context.activePredictions();
        List<DisasterIncident> incidents = context.activeIncidents();
        String lowerQ = question == null ? "" : question.toLowerCase(Locale.ROOT);

        boolean asksCyclone = containsAny(lowerQ, "zone", "risk", "cyclone", "storm", "landfall", "forecast", "wind");
        boolean asksShelter = containsAny(lowerQ, "shelter", "capacity", "bed", "sufficient", "evacuee", "camp");
        boolean asksSupply = containsAny(lowerQ, "supply", "supplies", "resource", "stock", "restock", "food", "water", "medical", "kit");
        boolean asksOverview = containsAny(lowerQ, "incident", "distress", "critical", "overview", "status", "summary");

        List<String> sections = new ArrayList<>();

        if (asksCyclone) {
            sections.add(buildCycloneRiskSection(predictions));
        }

        if (asksShelter) {
            sections.add(buildShelterCapacitySection(predictions, context));
        }

        if (asksSupply) {
            sections.add(buildSupplySection(predictions, context));
        }

        if (asksOverview || sections.isEmpty()) {
            long criticalIncidents = incidents.stream().filter(i -> i.getSeverity() == SeverityLevel.CRITICAL).count();
            sections.add("Operational snapshot: %d active cyclone forecast(s), %d active disaster incident(s) (%d CRITICAL), and %d pending distress request(s)."
                    .formatted(predictions.size(), incidents.size(), criticalIncidents, context.pendingDistressRequests().size()));
        }

        return String.join(" ", sections);
    }

    private static String buildCycloneRiskSection(List<CyclonePrediction> predictions) {
        if (predictions.isEmpty()) {
            return "No active cyclone predictions are currently recorded. Run a cyclone forecast scan to evaluate coastal risk.";
        }
        CyclonePrediction highest = predictions.stream()
                .max(Comparator.comparingInt(CyclonePrediction::getCycloneProbabilityPercent))
                .orElse(predictions.getFirst());
        return "Highest cyclone risk is in %s (%d%% probability, %s, landfall window %s). Projected impact zones: %s."
                .formatted(
                        highest.getRegion(),
                        highest.getCycloneProbabilityPercent(),
                        highest.getPredictedSeverity(),
                        highest.getEstimatedLandfallWindow(),
                        String.join(", ", highest.getProjectedImpactZonesList())
                );
    }

    private static String buildShelterCapacitySection(List<CyclonePrediction> predictions, OperationalContextSnapshot context) {
        int demandedBeds = predictions.stream().mapToInt(CyclonePrediction::getRecommendedShelterBeds).sum();
        int availableBeds = context.shelters().stream()
                .filter(s -> s.getStatus() != ShelterStatus.CLOSED)
                .mapToInt(s -> Math.max(0, s.getMaxCapacity() - s.getCurrentOccupancy()))
                .sum();
        String sufficiency = availableBeds >= demandedBeds
                ? "Current shelter capacity is SUFFICIENT (+%d surplus beds).".formatted(availableBeds - demandedBeds)
                : "Current shelter capacity is SHORT by %d beds; pre-open additional relief camps.".formatted(demandedBeds - availableBeds);
        return "Active cyclone forecasts project a demand of %d shelter beds; %d available beds currently exist across %d shelter(s). %s"
                .formatted(demandedBeds, availableBeds, context.shelters().size(), sufficiency);
    }

    private static String buildSupplySection(List<CyclonePrediction> predictions, OperationalContextSnapshot context) {
        int totalFood = predictions.stream().mapToInt(CyclonePrediction::getRecommendedFoodPackets).sum();
        int totalWater = predictions.stream().mapToInt(CyclonePrediction::getRecommendedWaterLiters).sum();
        int totalMed = predictions.stream().mapToInt(CyclonePrediction::getRecommendedMedicalKits).sum();
        List<ReliefResource> lowStock = context.resources().stream()
                .filter(r -> r.getInitialStock() > 0
                        && (Math.round((r.getAvailableStock() * 1000.0) / r.getInitialStock()) / 10.0) < 20.0)
                .toList();
        String lowStockSummary = lowStock.isEmpty()
                ? "No items currently below 20% threshold."
                : "Immediate restock (<20%) needed for: " + lowStock.stream()
                        .map(r -> "%s (%d/%d %s)".formatted(r.getName(), r.getAvailableStock(), r.getInitialStock(), r.getUnit()))
                        .collect(Collectors.joining(", ")) + ".";
        return "Recommended pre-landfall supply staging: %d food packets, %dL water, %d medical kits. %s"
                .formatted(totalFood, totalWater, totalMed, lowStockSummary);
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static int computeProbability(CycloneAnalysisInput input) {
        double score = 10.0;
        // Sea surface temp >= 26.5 C is primary tropical cyclogenesis threshold
        if (input.seaSurfaceTempC() >= 26.5) {
            score += Math.min(30.0, (input.seaSurfaceTempC() - 26.0) * 6.5);
        }
        // Lower atmospheric pressure below 1010 hPa sharply raises cyclone probability
        if (input.atmosphericPressureHpa() < 1010.0) {
            score += Math.min(30.0, (1010.0 - input.atmosphericPressureHpa()) * 0.85);
        }
        // Sustained wind speed contribution
        score += Math.min(35.0, Math.max(0.0, input.windSpeedKmph()) * 0.20);
        // High moisture (humidity >= 65%) supports storm intensification
        if (input.humidityPercent() >= 65.0) {
            score += Math.min(12.0, (input.humidityPercent() - 65.0) * 0.4);
        }
        return (int) Math.max(5, Math.min(98, Math.round(score)));
    }

    private static String classifySeverity(double windSpeedKmph, int probability) {
        if ((probability >= 95 && windSpeedKmph >= 166) || (probability >= 85 && windSpeedKmph >= 220)) {
            return "SUPER_CYCLONIC_STORM";
        }
        if ((probability >= 85 && windSpeedKmph >= 118) || probability >= 90) {
            return "VERY_SEVERE_CYCLONIC_STORM";
        }
        if (probability >= 75) {
            return "SEVERE_CYCLONIC_STORM";
        }
        if (probability >= 50) {
            return "CYCLONIC_STORM";
        }
        return "TROPICAL_DEPRESSION";
    }

    private static List<String> deriveImpactZones(String region) {
        String clean = region.trim();
        return List.of(
                clean + " - Coastal Belt",
                clean + " - Harbor & Low-Lying Wards"
        );
    }
}
