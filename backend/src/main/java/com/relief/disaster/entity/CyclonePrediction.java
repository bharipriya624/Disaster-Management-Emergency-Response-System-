package com.relief.disaster.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "cyclone_predictions")
public class CyclonePrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 180)
    private String region;

    @Column(nullable = false)
    private double seaSurfaceTempC;

    @Column(nullable = false)
    private double atmosphericPressureHpa;

    @Column(nullable = false)
    private double windSpeedKmph;

    @Column(nullable = false)
    private double humidityPercent;

    @Column(nullable = false)
    private int forecastHorizonDays;

    @Column(nullable = false)
    private int cycloneProbabilityPercent;

    @Column(nullable = false, length = 60)
    private String predictedSeverity;

    @Column(nullable = false, length = 120)
    private String estimatedLandfallWindow;

    @Column(nullable = false, length = 1000)
    private String projectedImpactZonesSerialized;

    @Column(nullable = false, length = 2000)
    private String riskSummary;

    @Column(nullable = false)
    private int recommendedShelterBeds;

    @Column(nullable = false)
    private int recommendedFoodPackets;

    @Column(nullable = false)
    private int recommendedWaterLiters;

    @Column(nullable = false)
    private int recommendedMedicalKits;

    @Column(nullable = false, length = 60)
    private String aiProviderUsed;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean earlyWarningTriggered = false;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public List<String> getProjectedImpactZonesList() {
        if (projectedImpactZonesSerialized == null || projectedImpactZonesSerialized.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(projectedImpactZonesSerialized.split("\\|\\|"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public void setProjectedImpactZonesList(List<String> zones) {
        if (zones == null || zones.isEmpty()) {
            this.projectedImpactZonesSerialized = "";
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String zone : zones) {
            if (zone == null) {
                continue;
            }
            String trimmed = zone.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int sepLen = sb.isEmpty() ? 0 : 2;
            int remaining = 1000 - sb.length() - sepLen;
            if (remaining <= 0) {
                break;
            }
            if (trimmed.length() > remaining) {
                if (sb.isEmpty()) {
                    sb.append(trimmed, 0, remaining);
                }
                break;
            }
            if (!sb.isEmpty()) {
                sb.append("||");
            }
            sb.append(trimmed);
        }
        this.projectedImpactZonesSerialized = sb.toString();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }

    public double getSeaSurfaceTempC() { return seaSurfaceTempC; }
    public void setSeaSurfaceTempC(double seaSurfaceTempC) { this.seaSurfaceTempC = seaSurfaceTempC; }

    public double getAtmosphericPressureHpa() { return atmosphericPressureHpa; }
    public void setAtmosphericPressureHpa(double atmosphericPressureHpa) { this.atmosphericPressureHpa = atmosphericPressureHpa; }

    public double getWindSpeedKmph() { return windSpeedKmph; }
    public void setWindSpeedKmph(double windSpeedKmph) { this.windSpeedKmph = windSpeedKmph; }

    public double getHumidityPercent() { return humidityPercent; }
    public void setHumidityPercent(double humidityPercent) { this.humidityPercent = humidityPercent; }

    public int getForecastHorizonDays() { return forecastHorizonDays; }
    public void setForecastHorizonDays(int forecastHorizonDays) { this.forecastHorizonDays = forecastHorizonDays; }

    public int getCycloneProbabilityPercent() { return cycloneProbabilityPercent; }
    public void setCycloneProbabilityPercent(int cycloneProbabilityPercent) { this.cycloneProbabilityPercent = cycloneProbabilityPercent; }

    public String getPredictedSeverity() { return predictedSeverity; }
    public void setPredictedSeverity(String predictedSeverity) { this.predictedSeverity = predictedSeverity; }

    public String getEstimatedLandfallWindow() { return estimatedLandfallWindow; }
    public void setEstimatedLandfallWindow(String estimatedLandfallWindow) { this.estimatedLandfallWindow = estimatedLandfallWindow; }

    public String getProjectedImpactZonesSerialized() { return projectedImpactZonesSerialized; }
    public void setProjectedImpactZonesSerialized(String projectedImpactZonesSerialized) { this.projectedImpactZonesSerialized = projectedImpactZonesSerialized; }

    public String getRiskSummary() { return riskSummary; }
    public void setRiskSummary(String riskSummary) { this.riskSummary = riskSummary; }

    public int getRecommendedShelterBeds() { return recommendedShelterBeds; }
    public void setRecommendedShelterBeds(int recommendedShelterBeds) { this.recommendedShelterBeds = recommendedShelterBeds; }

    public int getRecommendedFoodPackets() { return recommendedFoodPackets; }
    public void setRecommendedFoodPackets(int recommendedFoodPackets) { this.recommendedFoodPackets = recommendedFoodPackets; }

    public int getRecommendedWaterLiters() { return recommendedWaterLiters; }
    public void setRecommendedWaterLiters(int recommendedWaterLiters) { this.recommendedWaterLiters = recommendedWaterLiters; }

    public int getRecommendedMedicalKits() { return recommendedMedicalKits; }
    public void setRecommendedMedicalKits(int recommendedMedicalKits) { this.recommendedMedicalKits = recommendedMedicalKits; }

    public String getAiProviderUsed() { return aiProviderUsed; }
    public void setAiProviderUsed(String aiProviderUsed) { this.aiProviderUsed = aiProviderUsed; }

    public boolean isEarlyWarningTriggered() { return earlyWarningTriggered; }
    public void setEarlyWarningTriggered(boolean earlyWarningTriggered) { this.earlyWarningTriggered = earlyWarningTriggered; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public User getCreatedBy() { return createdBy; }
    public void setCreatedBy(User createdBy) { this.createdBy = createdBy; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
