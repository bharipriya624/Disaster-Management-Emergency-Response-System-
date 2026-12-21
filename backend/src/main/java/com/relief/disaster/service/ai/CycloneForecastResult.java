package com.relief.disaster.service.ai;

import java.util.List;

public record CycloneForecastResult(
        int cycloneProbabilityPercent,
        String predictedSeverity,
        String estimatedLandfallWindow,
        List<String> projectedImpactZones,
        String riskSummary,
        int recommendedShelterBeds,
        int recommendedFoodPackets,
        int recommendedWaterLiters,
        int recommendedMedicalKits,
        String aiProviderUsed
) {
}
