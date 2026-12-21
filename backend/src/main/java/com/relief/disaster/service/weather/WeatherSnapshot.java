package com.relief.disaster.service.weather;

public record WeatherSnapshot(
        String region,
        double seaSurfaceTempC,
        double atmosphericPressureHpa,
        double windSpeedKmph,
        double humidityPercent,
        String source
) {
}
