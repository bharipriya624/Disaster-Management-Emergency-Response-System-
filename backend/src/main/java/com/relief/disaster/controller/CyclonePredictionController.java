package com.relief.disaster.controller;

import com.relief.disaster.dto.cyclone.CycloneDtos.CycloneInsightRequest;
import com.relief.disaster.dto.cyclone.CycloneDtos.CycloneInsightResponse;
import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionRequest;
import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionResponse;
import com.relief.disaster.service.CyclonePredictionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ai/cyclone-prediction")
@Validated
@Tag(name = "AI Cyclone Prediction", description = "AI-powered cyclone forecasting, early warnings, and operational insights")
public class CyclonePredictionController {

    private final CyclonePredictionService cyclonePredictionService;

    public CyclonePredictionController(CyclonePredictionService cyclonePredictionService) {
        this.cyclonePredictionService = cyclonePredictionService;
    }

    @PostMapping
    @PreAuthorize("hasRole('AUTHORITY')")
    @Operation(summary = "Run AI cyclone forecast scan and trigger early warnings when probability >= 75%")
    public ResponseEntity<CyclonePredictionResponse> predictCyclone(
            @Valid @RequestBody CyclonePredictionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cyclonePredictionService.predictCyclone(request));
    }

    @GetMapping("/active")
    @Operation(summary = "Get active cyclone forecasts (optionally filtered by region)")
    public ResponseEntity<List<CyclonePredictionResponse>> getActiveForecasts(
            @RequestParam(required = false) @Size(max = 180, message = "Region filter must be at most 180 characters") String region
    ) {
        return ResponseEntity.ok(cyclonePredictionService.getActiveForecasts(region));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','RESOURCE_MANAGER','COORDINATOR')")
    @Operation(summary = "Get full cyclone forecast history")
    public ResponseEntity<List<CyclonePredictionResponse>> getHistory() {
        return ResponseEntity.ok(cyclonePredictionService.getForecastHistory());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a cyclone forecast by ID")
    public ResponseEntity<CyclonePredictionResponse> getForecast(
            @PathVariable @Positive(message = "Prediction ID must be positive") Long id
    ) {
        return ResponseEntity.ok(cyclonePredictionService.getForecast(id));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('AUTHORITY')")
    @Operation(summary = "Mark an active cyclone forecast as inactive")
    public ResponseEntity<CyclonePredictionResponse> deactivate(
            @PathVariable @Positive(message = "Prediction ID must be positive") Long id
    ) {
        return ResponseEntity.ok(cyclonePredictionService.deactivateForecast(id));
    }

    @PostMapping("/insights")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','RESOURCE_MANAGER','COORDINATOR')")
    @Operation(summary = "Ask AI operational insight questions based on active forecasts and incidents")
    public ResponseEntity<CycloneInsightResponse> askOperationalInsight(
            @Valid @RequestBody CycloneInsightRequest request
    ) {
        return ResponseEntity.ok(cyclonePredictionService.generateOperationalInsight(request));
    }
}
