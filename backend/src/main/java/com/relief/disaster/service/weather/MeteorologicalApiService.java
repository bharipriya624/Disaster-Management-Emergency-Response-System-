package com.relief.disaster.service.weather;

import com.relief.disaster.exception.BusinessRuleException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class MeteorologicalApiService implements IWeatherDataService {

    private static final Logger log = LoggerFactory.getLogger(MeteorologicalApiService.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

    private static final Set<String> GENERIC_LOCATION_WORDS = Set.of(
            "east", "west", "north", "south", "northeast", "northwest", "southeast", "southwest",
            "central", "coastal", "coast", "zone", "belt", "sector", "ward", "region", "area", "district"
    );

    private final RestClient restClient;
    private final String openWeatherApiKey;

    public MeteorologicalApiService(
            @Value("${app.weather.openweathermap.base-url:https://api.openweathermap.org/data/2.5}") String baseUrl,
            @Value("${app.weather.openweathermap.api-key:}") String openWeatherApiKey
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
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

        if (!fetchLiveWeather) {
            if (!allManualProvided) {
                throw new BusinessRuleException(
                        "Meteorological parameters (seaSurfaceTempC, atmosphericPressureHpa, windSpeedKmph, humidityPercent) are required when fetchLiveWeather is false."
                );
            }
            return new WeatherSnapshot(
                    region,
                    seaSurfaceTempC,
                    atmosphericPressureHpa,
                    windSpeedKmph,
                    humidityPercent,
                    "MANUAL_INPUT"
            );
        }

        if (!openWeatherApiKey.isEmpty()) {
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
        List<String> candidates = extractCandidateQueries(region);
        for (int i = 0; i < candidates.size(); i++) {
            String queryCity = candidates.get(i);
            try {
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

                JsonNode tempNode = root.path("main").path("temp");
                double temp = tempNode.isNumber()
                        ? tempNode.asDouble()
                        : (fallbackTempC != null ? fallbackTempC : 28.0);

                JsonNode pressureNode = root.path("main").path("pressure");
                double pressure = pressureNode.isNumber()
                        ? pressureNode.asDouble()
                        : (fallbackPressure != null ? fallbackPressure : 1005.0);

                JsonNode humidityNode = root.path("main").path("humidity");
                double humidity = humidityNode.isNumber()
                        ? humidityNode.asDouble()
                        : (fallbackHumidity != null ? fallbackHumidity : 75.0);

                JsonNode windSpeedNode = root.path("wind").path("speed");
                double windKmph;
                if (windSpeedNode.isNumber()) {
                    double windMs = Math.max(0.0, windSpeedNode.asDouble());
                    windKmph = Math.round(windMs * 3.6 * 10.0) / 10.0;
                } else {
                    windKmph = fallbackWindKmph != null ? fallbackWindKmph : 35.0;
                }

                return new WeatherSnapshot(region, temp, pressure, windKmph, humidity, "OPENWEATHERMAP_API");
            } catch (RestClientResponseException ex) {
                if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value() && i + 1 < candidates.size()) {
                    log.debug("OpenWeatherMap query '{}' returned 404 for region='{}'; trying next location candidate.",
                            queryCity, region);
                    continue;
                }
                log.warn("OpenWeatherMap lookup failed for region='{}' (HTTP status {}); falling back to provided metrics.",
                        region, ex.getStatusCode().value());
                return null;
            } catch (Exception ex) {
                log.warn("OpenWeatherMap lookup failed for region='{}' ({}); falling back to provided metrics.",
                        region, ex.getClass().getSimpleName());
                return null;
            }
        }
        return null;
    }

    static List<String> extractCandidateQueries(String region) {
        if (region == null || region.isBlank()) {
            return List.of("");
        }
        String trimmed = region.trim();
        Set<String> specific = new LinkedHashSet<>();
        Set<String> generic = new LinkedHashSet<>();

        String[] dashParts = trimmed.split("\\s*[-–—|/]\\s*");
        if (dashParts.length > 1) {
            for (String part : dashParts) {
                classifyCandidate(part, specific, generic);
            }
        } else {
            // Preserve "City, CC" (e.g., "Chennai, IN") as primary candidate before splitting on comma.
            if (trimmed.contains(",")) {
                String[] commaParts = trimmed.split("\\s*,\\s*");
                if (commaParts.length == 2 && commaParts[1].length() == 2) {
                    specific.add(commaParts[0].trim() + "," + commaParts[1].trim());
                } else {
                    for (String part : commaParts) {
                        classifyCandidate(part, specific, generic);
                    }
                }
            }
            classifyCandidate(trimmed, specific, generic);
        }

        List<String> ordered = new ArrayList<>(specific);
        for (String candidate : generic) {
            if (!ordered.contains(candidate)) {
                ordered.add(candidate);
            }
        }
        if (ordered.isEmpty()) {
            ordered.add(trimmed);
        }
        return ordered;
    }

    private static void classifyCandidate(String raw, Set<String> specific, Set<String> generic) {
        String candidate = raw == null ? "" : raw.trim();
        if (candidate.isEmpty()) {
            return;
        }
        if (isGenericDirectionalLabel(candidate)) {
            generic.add(candidate);
        } else {
            specific.add(candidate);
        }
    }

    private static boolean isGenericDirectionalLabel(String text) {
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ").trim();
        if (cleaned.isEmpty()) {
            return true;
        }
        String[] tokens = cleaned.split("\\s+");
        for (String token : tokens) {
            if (!GENERIC_LOCATION_WORDS.contains(token)) {
                return false;
            }
        }
        return true;
    }
}
