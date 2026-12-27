package com.relief.disaster.dto.cyclone;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class CycloneDtos {

    private CycloneDtos() {
    }

    public record CyclonePredictionRequest(
            @NotBlank(message = "Region is required")
            @Size(max = 180, message = "Region must be at most 180 characters")
            String region,

            @DecimalMin(value = "15.0", message = "Sea surface temperature must be >= 15.0 C")
            @DecimalMax(value = "40.0", message = "Sea surface temperature must be <= 40.0 C")
            Double seaSurfaceTempC,

            @DecimalMin(value = "850.0", message = "Atmospheric pressure must be >= 850 hPa")
            @DecimalMax(value = "1050.0", message = "Atmospheric pressure must be <= 1050 hPa")
            Double atmosphericPressureHpa,

            @DecimalMin(value = "0.0", message = "Wind speed cannot be negative")
            @DecimalMax(value = "400.0", message = "Wind speed must be <= 400 km/h")
            Double windSpeedKmph,

            @DecimalMin(value = "0.0", message = "Humidity must be >= 0%")
            @DecimalMax(value = "100.0", message = "Humidity must be <= 100%")
            Double humidityPercent,

            @NotNull(message = "Forecast horizon days is required")
            @Min(value = 1, message = "Forecast horizon must be at least 1 day")
            @Max(value = 14, message = "Forecast horizon must be at most 14 days")
            Integer forecastHorizonDays,

            Boolean fetchLiveWeather
    ) {
    }

    public record CyclonePredictionResponse(
            Long predictionId,
            String region,
            double seaSurfaceTempC,
            double atmosphericPressureHpa,
            double windSpeedKmph,
            double humidityPercent,
            int forecastHorizonDays,
            int cycloneProbabilityPercent,
            String predictedSeverity,
            String estimatedLandfallWindow,
            List<String> projectedImpactZones,
            String riskSummary,
            int recommendedShelterBeds,
            int recommendedFoodPackets,
            int recommendedWaterLiters,
            int recommendedMedicalKits,
            String aiProviderUsed,
            boolean earlyWarningTriggered,
            boolean active,
            Instant createdAt
    ) {
    }

    public record CycloneInsightRequest(
            @NotBlank(message = "Question is required")
            @Size(max = 1000, message = "Question must be at most 1000 characters")
            String question
    ) {
    }

    public record CycloneInsightResponse(
            String question,
            String answer,
            String aiProviderUsed,
            int activeForecastCount,
            int activeIncidentCount,
            Instant generatedAt
    ) {
    }
}
