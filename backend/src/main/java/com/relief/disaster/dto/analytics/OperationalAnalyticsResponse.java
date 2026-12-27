package com.relief.disaster.dto.analytics;

public record OperationalAnalyticsResponse(
        long totalIncidents,
        long activeIncidents,
        long resolvedOrClosedIncidents,
        long criticalActiveIncidents,
        long pendingDistressRequests,
        long immediateFlaggedDistressRequests,
        long totalRescueTeams,
        long availableRescueTeams,
        long deployedRescueTeams,
        long completedMissions,
        double averageRescueResponseMinutes,
        long totalShelters,
        long totalShelterCapacity,
        long totalShelterOccupancy,
        double overallShelterOccupancyPercent,
        long nearFullSheltersCount,
        long totalEvacuees,
        long urgentMedicalEvacuees,
        long totalResources,
        long lowStockResourcesCount,
        long activeCycloneForecasts,
        long totalForecastsGenerated,
        long highRiskForecastsCount
) {
}
