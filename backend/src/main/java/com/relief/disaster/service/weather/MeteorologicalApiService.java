package com.relief.disaster.service.weather;

import com.relief.disaster.exception.BusinessRuleException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@Service
public class MeteorologicalApiService implements IWeatherDataService {

    private static final Logger log = LoggerFactory.getLogger(MeteorologicalApiService.class);

    private final RestClient restClient;
    private final String openWeatherApiKey;

    public MeteorologicalApiService(
            @Value("${app.weather.openweathermap.base-url:https://api.openweathermap.org/data/2.5}") String baseUrl,
            @Value("${app.weather.openweathermap.api-key:}") String openWeatherApiKey
    ) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.openWeatherApiKey = openWeatherApiKey == null ? "" : openWeatherApiKey.trim();
    }

    @Override
    public WeatherSnapshot resolveWeatherMetrics(
            String region,
            Double seaSurfaceTempC,
            Double atmosphericPressureHpa,
            Double windSpeedKmph,
            Double humidityPercent,
            boolean fetchLiveWeather
    ) {
        boolean allManualProvided = seaSurfaceTempC != null
                && atmosphericPressureHpa != null
                && windSpeedKmph != null
                && humidityPercent != null;

        if (!fetchLiveWeather && allManualProvided) {
            return new WeatherSnapshot(
                    region,
                    seaSurfaceTempC,
                    atmosphericPressureHpa,
                    windSpeedKmph,
                    humidityPercent,
                    "MANUAL_INPUT"
            );
        }

        if (!openWeatherApiKey.isEmpty() && (fetchLiveWeather || !allManualProvided)) {
            WeatherSnapshot live = tryFetchOpenWeather(region, seaSurfaceTempC, atmosphericPressureHpa, windSpeedKmph, humidityPercent);
            if (live != null) {
                return live;
            }
        }

        if (!allManualProvided) {
            throw new BusinessRuleException(
                    "Meteorological parameters (seaSurfaceTempC, atmosphericPressureHpa, windSpeedKmph, humidityPercent) are required when live weather API is unavailable."
            );
        }

        return new WeatherSnapshot(
                region,
                seaSurfaceTempC,
                atmosphericPressureHpa,
                windSpeedKmph,
                humidityPercent,
                "MANUAL_SIMULATION"
        );
    }

    private WeatherSnapshot tryFetchOpenWeather(
            String region,
            Double fallbackTempC,
            Double fallbackPressure,
            Double fallbackWindKmph,
            Double fallbackHumidity
    ) {
        try {
            String queryCity = extractPrimaryLocationToken(region);
            JsonNode root = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/weather")
                            .queryParam("q", queryCity)
                            .queryParam("appid", openWeatherApiKey)
                            .queryParam("units", "metric")
                            .build())
                    .retrieve()
                    .body(JsonNode.class);

            if (root == null || root.path("main").isMissingNode()) {
                return null;
            }

            double temp = root.path("main").has("temp")
                    ? root.path("main").path("temp").asDouble()
                    : (fallbackTempC != null ? fallbackTempC : 28.0);
            double pressure = root.path("main").has("pressure")
                    ? root.path("main").path("pressure").asDouble()
                    : (fallbackPressure != null ? fallbackPressure : 1005.0);
            double humidity = root.path("main").has("humidity")
                    ? root.path("main").path("humidity").asDouble()
                    : (fallbackHumidity != null ? fallbackHumidity : 75.0);
            double windMs = root.path("wind").has("speed")
                    ? root.path("wind").path("speed").asDouble()
                    : 0.0;
            double windKmph = windMs > 0
                    ? Math.round(windMs * 3.6 * 10.0) / 10.0
                    : (fallbackWindKmph != null ? fallbackWindKmph : 35.0);

            return new WeatherSnapshot(region, temp, pressure, windKmph, humidity, "OPENWEATHERMAP_API");
        } catch (Exception ex) {
            log.warn("OpenWeatherMap lookup failed for region='{}'; falling back to provided metrics: {}", region, ex.getMessage());
            return null;
        }
    }

    private static String extractPrimaryLocationToken(String region) {
        String[] parts = region.split("[-,]");
        return parts.length > 0 ? parts[0].trim() : region.trim();
    }
}
