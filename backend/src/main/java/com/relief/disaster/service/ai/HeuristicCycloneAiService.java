package com.relief.disaster.service.ai;

import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.entity.enums.ShelterStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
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
        int offsetDays = Math.max(1, Math.min(input.forecastHorizonDays(), 5));
        String landfallWindow = today.plusDays(Math.max(1, offsetDays - 1)) + " to " + today.plusDays(offsetDays);

        List<String> impactZones = deriveImpactZones(input.region());

        double severityFactor = Math.max(0.35, probability / 100.0);
        int beds = (int) Math.round(350 * severityFactor + input.windSpeedKmph() * 1.4);
        int foodPackets = beds * 3;
        int waterLiters = beds * 6;
        int medicalKits = Math.max(30, (int) Math.round(beds * 0.35));

        int leadHours = Math.max(24, offsetDays * 24);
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
        String lowerQ = question.toLowerCase(Locale.ROOT);

        if (lowerQ.contains("zone") || lowerQ.contains("risk") || lowerQ.contains("cyclone")) {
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

        if (lowerQ.contains("shelter") || lowerQ.contains("capacity") || lowerQ.contains("bed") || lowerQ.contains("sufficient")) {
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

        if (lowerQ.contains("supply") || lowerQ.contains("resource") || lowerQ.contains("stock") || lowerQ.contains("restock") || lowerQ.contains("food") || lowerQ.contains("water") || lowerQ.contains("medical")) {
            int totalFood = predictions.stream().mapToInt(CyclonePrediction::getRecommendedFoodPackets).sum();
            int totalWater = predictions.stream().mapToInt(CyclonePrediction::getRecommendedWaterLiters).sum();
            int totalMed = predictions.stream().mapToInt(CyclonePrediction::getRecommendedMedicalKits).sum();
            List<ReliefResource> lowStock = context.resources().stream()
                    .filter(r -> r.getInitialStock() > 0 && ((r.getAvailableStock() * 100.0) / r.getInitialStock()) < 20.0)
                    .toList();
            String lowStockSummary = lowStock.isEmpty()
                    ? "No items currently below 20% threshold."
                    : "Immediate restock (<20%%) needed for: " + lowStock.stream()
                            .map(r -> "%s (%d/%d %s)".formatted(r.getName(), r.getAvailableStock(), r.getInitialStock(), r.getUnit()))
                            .collect(Collectors.joining(", ")) + ".";
            return "Recommended pre-landfall supply staging: %d food packets, %dL water, %d medical kits. %s"
                    .formatted(totalFood, totalWater, totalMed, lowStockSummary);
        }

        long criticalIncidents = incidents.stream().filter(i -> i.getSeverity() == SeverityLevel.CRITICAL).count();
        return "Operational snapshot: %d active cyclone forecast(s), %d active disaster incident(s) (%d CRITICAL), and %d pending distress request(s)."
                .formatted(predictions.size(), incidents.size(), criticalIncidents, context.pendingDistressRequests().size());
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
        score += Math.min(25.0, input.windSpeedKmph() * 0.22);
        // High moisture (humidity >= 70%) supports storm intensification
        if (input.humidityPercent() >= 65.0) {
            score += Math.min(12.0, (input.humidityPercent() - 65.0) * 0.4);
        }
        return (int) Math.max(5, Math.min(98, Math.round(score)));
    }

    private static String classifySeverity(double windSpeedKmph, int probability) {
        if (windSpeedKmph >= 220 || probability >= 94) {
            return "SUPER_CYCLONIC_STORM";
        }
        if (windSpeedKmph >= 166 || probability >= 88) {
            return "VERY_SEVERE_CYCLONIC_STORM";
        }
        if (windSpeedKmph >= 89 || probability >= 72) {
            return "SEVERE_CYCLONIC_STORM";
        }
        if (windSpeedKmph >= 62 || probability >= 50) {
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
