package com.relief.disaster.service.ai;

import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.DistressRequest;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.Shelter;

import java.util.List;

public record OperationalContextSnapshot(
        List<CyclonePrediction> activePredictions,
        List<DisasterIncident> activeIncidents,
        List<DistressRequest> pendingDistressRequests,
        List<Shelter> shelters,
        List<ReliefResource> resources
) {
}
