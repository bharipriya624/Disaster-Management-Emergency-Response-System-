package com.relief.disaster.config;

import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionResponse;
import com.relief.disaster.service.CyclonePredictionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.scheduler.cyclone-scan.enabled", havingValue = "true")
public class CycloneForecastScheduler {

    private static final Logger log = LoggerFactory.getLogger(CycloneForecastScheduler.class);

    private final CyclonePredictionService cyclonePredictionService;
    private final List<String> targetRegions;

    public CycloneForecastScheduler(
            CyclonePredictionService cyclonePredictionService,
            @Value("${app.scheduler.target-regions:East Coast - Bay of Bengal}") String targetRegions
    ) {
        this.cyclonePredictionService = cyclonePredictionService;
        this.targetRegions = Arrays.stream(targetRegions.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    @Scheduled(cron = "${app.scheduler.cyclone-scan.cron:0 0 */6 * * *}")
    public void runScheduledCoastalScans() {
        for (String region : targetRegions) {
            try {
                CyclonePredictionResponse result = cyclonePredictionService.runScheduledCoastalScan(region);
                if (result != null) {
                    log.info("Scheduled coastal cyclone scan completed for region='{}': predictionId={}, probability={}%, earlyWarning={}",
                            region, result.predictionId(), result.cycloneProbabilityPercent(), result.earlyWarningTriggered());
                } else {
                    log.info("Scheduled coastal cyclone scan completed for region='{}'", region);
                }
            } catch (Exception ex) {
                log.warn("Scheduled coastal cyclone scan failed for region='{}': {}", region, ex.getMessage(), ex);
            }
        }
    }
}
