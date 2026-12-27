package com.relief.disaster.service.ai;

public record CycloneAnalysisInput(
        String region,
        double seaSurfaceTempC,
        double atmosphericPressureHpa,
        double windSpeedKmph,
        double humidityPercent,
        int forecastHorizonDays,
        String weatherSource
) {
}
