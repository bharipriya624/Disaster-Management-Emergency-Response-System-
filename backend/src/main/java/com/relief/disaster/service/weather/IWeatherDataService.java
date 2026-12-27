package com.relief.disaster.service.weather;

public interface IWeatherDataService {
    WeatherSnapshot resolveWeatherMetrics(
            String region,
            Double seaSurfaceTempC,
            Double atmosphericPressureHpa,
            Double windSpeedKmph,
            Double humidityPercent,
            boolean fetchLiveWeather
    );
}
