package com.relief.disaster.controller;

import com.relief.disaster.dto.analytics.OperationalAnalyticsResponse;
import com.relief.disaster.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
@Tag(name = "Reporting & Analytics", description = "System-wide operational metrics across forecasts, incidents, rescues, shelters, and resources")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('AUTHORITY','RESCUE_LEAD','RESOURCE_MANAGER','COORDINATOR')")
    @Operation(summary = "Get aggregated emergency operational metrics")
    public ResponseEntity<OperationalAnalyticsResponse> getSummary() {
        return ResponseEntity.ok(analyticsService.getOperationalSummary());
    }
}
