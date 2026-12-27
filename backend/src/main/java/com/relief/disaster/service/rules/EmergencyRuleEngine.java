package com.relief.disaster.service.rules;

import com.relief.disaster.entity.CyclonePrediction;
import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.DistressRequest;
import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.entity.enums.DisasterType;
import com.relief.disaster.entity.enums.DistressStatus;
import com.relief.disaster.entity.enums.NotificationType;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.entity.enums.ShelterStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import com.relief.disaster.exception.BusinessRuleException;
import com.relief.disaster.exception.DuplicateResourceException;
import com.relief.disaster.repository.DisasterIncidentRepository;
import com.relief.disaster.repository.DistressRequestRepository;
import com.relief.disaster.service.notification.NotificationDispatcher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class EmergencyRuleEngine {

    private final DisasterIncidentRepository incidentRepository;
    private final DistressRequestRepository distressRequestRepository;
    private final NotificationDispatcher notificationDispatcher;
    private final int cycloneWarningThresholdPercent;
    private final int duplicateIncidentWindowHours;

    public EmergencyRuleEngine(
            DisasterIncidentRepository incidentRepository,
            DistressRequestRepository distressRequestRepository,
            NotificationDispatcher notificationDispatcher,
            @Value("${app.rules.cyclone-warning-threshold-percent:75}") int cycloneWarningThresholdPercent,
            @Value("${app.rules.duplicate-incident-window-hours:6}") int duplicateIncidentWindowHours
    ) {
        this.incidentRepository = incidentRepository;
        this.distressRequestRepository = distressRequestRepository;
        this.notificationDispatcher = notificationDispatcher;
        this.cycloneWarningThresholdPercent = cycloneWarningThresholdPercent;
        this.duplicateIncidentWindowHours = duplicateIncidentWindowHours;
    }

    /**
     * Rule 1: Trigger mandatory coastal evacuation alerts when AI-predicted cyclone probability >= threshold (default 75%).
     */
    public boolean applyCycloneEarlyWarningRule(CyclonePrediction prediction) {
        if (prediction.getCycloneProbabilityPercent() < cycloneWarningThresholdPercent) {
            prediction.setEarlyWarningTriggered(false);
            return false;
        }
        prediction.setEarlyWarningTriggered(true);
        String title = "Mandatory Coastal Early Warning: " + prediction.getRegion();
        String message = "%d%% probability of %s (%s). Zones: %s. Pre-open shelters (%d beds) and stage %d food packets, %dL water, %d medical kits."
                .formatted(
                        prediction.getCycloneProbabilityPercent(),
                        prediction.getPredictedSeverity(),
                        prediction.getEstimatedLandfallWindow(),
                        String.join(", ", prediction.getProjectedImpactZonesList()),
                        prediction.getRecommendedShelterBeds(),
                        prediction.getRecommendedFoodPackets(),
                        prediction.getRecommendedWaterLiters(),
                        prediction.getRecommendedMedicalKits()
                );

        notificationDispatcher.dispatch(NotificationType.CYCLONE_EARLY_WARNING, "ALL", title, message);
        return true;
    }

    /**
     * Rule 3: Detect duplicate disaster reports by disaster type, overlapping location, and configurable time window.
     */
    public void validateNoDuplicateIncident(DisasterType disasterType, String location) {
        Instant windowStart = Instant.now().minus(duplicateIncidentWindowHours, ChronoUnit.HOURS);
        List<DisasterIncident> recentOpenIncidents = incidentRepository.findByDisasterTypeAndStatusNotInAndCreatedAtAfter(
                disasterType,
                List.of(DisasterStatus.RESOLVED, DisasterStatus.CLOSED),
                windowStart
        );

        for (DisasterIncident existing : recentOpenIncidents) {
            if (locationsOverlap(existing.getLocation(), location)) {
                throw new DuplicateResourceException(
                        "Duplicate active %s incident already reported for overlapping location '%s' within the last %d hours (incidentId=%d)."
                                .formatted(disasterType, existing.getLocation(), duplicateIncidentWindowHours, existing.getId())
                );
            }
        }
    }

    /**
     * Rule 2: CRITICAL incidents notify command/rescue leads and flag matching pending distress requests for immediate dispatch.
     */
    public int applyCriticalIncidentRule(DisasterIncident incident) {
        if (incident.getSeverity() != SeverityLevel.CRITICAL
                || incident.getStatus() == DisasterStatus.RESOLVED
                || incident.getStatus() == DisasterStatus.CLOSED) {
            return 0;
        }

        List<DistressRequest> pending = distressRequestRepository.findByStatus(DistressStatus.PENDING);
        int flaggedCount = 0;
        for (DistressRequest req : pending) {
            boolean sameIncident = req.getDisasterIncident() != null
                    && req.getDisasterIncident().getId().equals(incident.getId());
            boolean sameZone = locationsOverlap(req.getLocation(), incident.getLocation());

            if ((sameIncident || sameZone) && !req.isFlaggedImmediate()) {
                req.setFlaggedImmediate(true);
                distressRequestRepository.save(req);
                flaggedCount++;
            }
        }

        String title = "CRITICAL Disaster Alert: " + incident.getTitle();
        String message = "%s reported at %s (%s). %d pending distress request(s) flagged for immediate dispatch."
                .formatted(incident.getDisasterType(), incident.getLocation(), incident.getDescription(), flaggedCount);
        notificationDispatcher.dispatch(NotificationType.CRITICAL_DISASTER_ALERT, "AUTHORITY", title, message);
        notificationDispatcher.dispatch(NotificationType.CRITICAL_DISASTER_ALERT, "RESCUE_LEAD", title, message);
        return flaggedCount;
    }

    /**
     * Rule 2 (Distress side): Flag distress requests for immediate dispatch when urgency is CRITICAL
     * or when linked/overlapping with an open (ACTIVE or CONTAINED) CRITICAL disaster incident.
     */
    public boolean shouldFlagImmediateDistress(UrgencyLevel urgency, String location, DisasterIncident linkedIncident) {
        if (urgency == UrgencyLevel.CRITICAL) {
            return true;
        }
        if (linkedIncident != null
                && linkedIncident.getSeverity() == SeverityLevel.CRITICAL
                && isOpenIncidentStatus(linkedIncident.getStatus())) {
            return true;
        }
        return incidentRepository.findBySeverityOrderByCreatedAtDesc(SeverityLevel.CRITICAL).stream()
                .filter(i -> isOpenIncidentStatus(i.getStatus()))
                .anyMatch(i -> locationsOverlap(i.getLocation(), location));
    }

    /**
     * Rule 4: Validate resource allocation against available stock and trigger low-stock alert below 20.0% (1-decimal rounded).
     */
    public void validateResourceAllocation(ReliefResource resource, int requestedQuantity) {
        if (requestedQuantity <= 0) {
            throw new BusinessRuleException("Allocation quantity must be greater than zero");
        }
        if (requestedQuantity > resource.getAvailableStock()) {
            throw new BusinessRuleException(
                    "Insufficient stock for '%s': requested %d %s, available %d %s."
                            .formatted(resource.getName(), requestedQuantity, resource.getUnit(),
                                    resource.getAvailableStock(), resource.getUnit())
            );
        }
    }

    public boolean evaluateLowStockAndNotify(ReliefResource resource) {
        if (resource.getInitialStock() <= 0) {
            return false;
        }
        double remainingPercent = Math.round((resource.getAvailableStock() * 1000.0) / resource.getInitialStock()) / 10.0;
        if (remainingPercent < 20.0 && !resource.isLowStockAlertSent()) {
            resource.setLowStockAlertSent(true);
            String title = "Low Resource Stock Alert: " + resource.getName();
            String message = "%s (%s) at %s dropped to %d/%d %s (%.1f%% remaining, below 20%% threshold)."
                    .formatted(
                            resource.getName(),
                            resource.getCategory(),
                            resource.getWarehouseLocation(),
                            resource.getAvailableStock(),
                            resource.getInitialStock(),
                            resource.getUnit(),
                            remainingPercent
                    );
            notificationDispatcher.dispatch(NotificationType.LOW_STOCK_WARNING, "RESOURCE_MANAGER", title, message);
            notificationDispatcher.dispatch(NotificationType.LOW_STOCK_WARNING, "AUTHORITY", title, message);
            return true;
        }
        return false;
    }

    /**
     * Rule 5: Block check-ins when CLOSED, FULL, or at 100% shelter occupancy and trigger capacity warnings once at >= 85%.
     */
    public void validateShelterCheckIn(Shelter shelter) {
        if (shelter.getStatus() == ShelterStatus.CLOSED) {
            throw new BusinessRuleException("Shelter '%s' is currently CLOSED and cannot accept evacuees."
                    .formatted(shelter.getName()));
        }
        if (shelter.getCurrentOccupancy() >= shelter.getMaxCapacity()) {
            throw new BusinessRuleException(
                    "Shelter '%s' is at 100%% capacity (%d/%d). Check-in blocked."
                            .formatted(shelter.getName(), shelter.getCurrentOccupancy(), shelter.getMaxCapacity())
            );
        }
        if (shelter.getStatus() == ShelterStatus.FULL) {
            throw new BusinessRuleException("Shelter '%s' is currently FULL and cannot accept evacuees."
                    .formatted(shelter.getName()));
        }
    }

    public boolean evaluateShelterCapacityAfterCheckIn(Shelter shelter) {
        double occupancyPercent = shelter.getMaxCapacity() > 0
                ? Math.round((shelter.getCurrentOccupancy() * 1000.0) / shelter.getMaxCapacity()) / 10.0
                : 100.0;

        if (shelter.getCurrentOccupancy() >= shelter.getMaxCapacity()) {
            boolean wasAlreadyFull = shelter.getStatus() == ShelterStatus.FULL;
            shelter.setStatus(ShelterStatus.FULL);
            shelter.setNearCapacityAlertSent(true);
            if (!wasAlreadyFull) {
                String title = "Shelter Full (100%): " + shelter.getName();
                String message = "Shelter '%s' (%s) reached full capacity (%d/%d). Divert incoming evacuees."
                        .formatted(shelter.getName(), shelter.getLocation(),
                                shelter.getCurrentOccupancy(), shelter.getMaxCapacity());
                notificationDispatcher.dispatch(NotificationType.SHELTER_CAPACITY_ALERT, "COORDINATOR", title, message);
                notificationDispatcher.dispatch(NotificationType.SHELTER_CAPACITY_ALERT, "AUTHORITY", title, message);
                return true;
            }
            return false;
        }

        if (occupancyPercent >= 85.0 && !shelter.isNearCapacityAlertSent()) {
            shelter.setNearCapacityAlertSent(true);
            String title = "Shelter Capacity Warning (>=85%): " + shelter.getName();
            String message = "Shelter '%s' (%s) is at %.1f%% occupancy (%d/%d beds)."
                    .formatted(shelter.getName(), shelter.getLocation(), occupancyPercent,
                            shelter.getCurrentOccupancy(), shelter.getMaxCapacity());
            notificationDispatcher.dispatch(NotificationType.SHELTER_CAPACITY_ALERT, "COORDINATOR", title, message);
            notificationDispatcher.dispatch(NotificationType.SHELTER_CAPACITY_ALERT, "AUTHORITY", title, message);
            return true;
        }
        return false;
    }

    public static boolean locationsOverlap(String first, String second) {
        if (first == null || second == null) {
            return false;
        }
        Set<String> tokensA = tokenize(first);
        Set<String> tokensB = tokenize(second);
        if (tokensA.isEmpty() || tokensB.isEmpty()) {
            return false;
        }
        return tokensA.containsAll(tokensB) || tokensB.containsAll(tokensA);
    }

    private static boolean isOpenIncidentStatus(DisasterStatus status) {
        return status == DisasterStatus.ACTIVE || status == DisasterStatus.CONTAINED;
    }

    private static Set<String> tokenize(String value) {
        String cleaned = value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", " ")
                .trim();
        if (cleaned.isEmpty()) {
            return Collections.emptySet();
        }
        return Arrays.stream(cleaned.split("\\s+"))
                .filter(token -> !token.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
