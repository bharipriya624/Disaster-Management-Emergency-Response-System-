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
import com.relief.disaster.entity.enums.ResourceCategory;
import com.relief.disaster.entity.enums.SeverityLevel;
import com.relief.disaster.entity.enums.ShelterStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import com.relief.disaster.exception.BusinessRuleException;
import com.relief.disaster.exception.DuplicateResourceException;
import com.relief.disaster.repository.DisasterIncidentRepository;
import com.relief.disaster.repository.DistressRequestRepository;
import com.relief.disaster.service.notification.NotificationDispatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmergencyRuleEngineTest {

    @Mock
    private DisasterIncidentRepository incidentRepository;

    @Mock
    private DistressRequestRepository distressRequestRepository;

    @Mock
    private NotificationDispatcher notificationDispatcher;

    private EmergencyRuleEngine ruleEngine;

    @BeforeEach
    void setUp() {
        ruleEngine = new EmergencyRuleEngine(
                incidentRepository,
                distressRequestRepository,
                notificationDispatcher,
                75,
                6
        );
    }

    @Test
    void triggersEarlyWarningWhenProbabilityMeetsThreshold() {
        CyclonePrediction prediction = new CyclonePrediction();
        prediction.setRegion("East Coast - Bay of Bengal");
        prediction.setCycloneProbabilityPercent(84);
        prediction.setPredictedSeverity("SEVERE_CYCLONIC_STORM");
        prediction.setEstimatedLandfallWindow("2026-12-22 to 2026-12-23");
        prediction.setProjectedImpactZonesList(List.of("Ward 14 - East Coast"));
        prediction.setRecommendedShelterBeds(300);
        prediction.setRecommendedFoodPackets(900);
        prediction.setRecommendedWaterLiters(1800);
        prediction.setRecommendedMedicalKits(105);

        boolean triggered = ruleEngine.applyCycloneEarlyWarningRule(prediction);

        assertThat(triggered).isTrue();
        assertThat(prediction.isEarlyWarningTriggered()).isTrue();
        verify(notificationDispatcher).dispatch(
                eq(NotificationType.CYCLONE_EARLY_WARNING),
                eq("ALL"),
                anyString(),
                anyString()
        );
    }

    @Test
    void skipsEarlyWarningWhenProbabilityBelowThreshold() {
        CyclonePrediction prediction = new CyclonePrediction();
        prediction.setRegion("West Coast");
        prediction.setCycloneProbabilityPercent(60);
        prediction.setEarlyWarningTriggered(true);

        boolean triggered = ruleEngine.applyCycloneEarlyWarningRule(prediction);

        assertThat(triggered).isFalse();
        assertThat(prediction.isEarlyWarningTriggered()).isFalse();
        verify(notificationDispatcher, never()).dispatch(any(), anyString(), anyString(), anyString());
    }

    @Test
    void locationsOverlapUsesTokenMatchingWithoutFalsePositives() {
        assertThat(EmergencyRuleEngine.locationsOverlap("Ward 1", "Ward 14")).isFalse();
        assertThat(EmergencyRuleEngine.locationsOverlap("East Coast Ward 14", "Ward 14 East Coast")).isTrue();
        assertThat(EmergencyRuleEngine.locationsOverlap("Ward 14, East Zone", "Ward 14")).isTrue();
        assertThat(EmergencyRuleEngine.locationsOverlap("Harbor Sector 3", "Harbor Sector 3 - Pier")).isTrue();
        assertThat(EmergencyRuleEngine.locationsOverlap("---", "Ward 14")).isFalse();
        assertThat(EmergencyRuleEngine.locationsOverlap("---", "---")).isFalse();
        assertThat(EmergencyRuleEngine.locationsOverlap(null, "Ward 14")).isFalse();
    }

    @Test
    void rejectsDuplicateActiveIncidentInOverlappingLocationButAllowsWard1VsWard14() {
        DisasterIncident existing = new DisasterIncident();
        existing.setId(10L);
        existing.setDisasterType(DisasterType.CYCLONE);
        existing.setLocation("Ward 14, East Zone");
        existing.setStatus(DisasterStatus.ACTIVE);

        when(incidentRepository.findByDisasterTypeAndStatusNotInAndCreatedAtAfter(
                eq(DisasterType.CYCLONE),
                anyCollection(),
                any()
        )).thenReturn(List.of(existing));

        // Non-overlapping Ward 1 passes
        ruleEngine.validateNoDuplicateIncident(DisasterType.CYCLONE, "Ward 1");

        // Overlapping Ward 14 fails
        assertThatThrownBy(() -> ruleEngine.validateNoDuplicateIncident(DisasterType.CYCLONE, "Ward 14"))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("Duplicate active CYCLONE incident");
    }

    @Test
    void criticalIncidentFlagsMatchingPendingDistressRequests() {
        DisasterIncident incident = new DisasterIncident();
        incident.setId(5L);
        incident.setTitle("Coastal Surge");
        incident.setDisasterType(DisasterType.CYCLONE);
        incident.setLocation("Harbor Sector 3");
        incident.setSeverity(SeverityLevel.CRITICAL);
        incident.setStatus(DisasterStatus.ACTIVE);
        incident.setDescription("Severe surge");

        DistressRequest matching = new DistressRequest();
        matching.setId(101L);
        matching.setLocation("Harbor Sector 3 - Pier");
        matching.setUrgency(UrgencyLevel.HIGH);
        matching.setFlaggedImmediate(false);

        DistressRequest distant = new DistressRequest();
        distant.setId(102L);
        distant.setLocation("North Highlands");
        distant.setUrgency(UrgencyLevel.MEDIUM);
        distant.setFlaggedImmediate(false);

        when(distressRequestRepository.findByStatus(DistressStatus.PENDING))
                .thenReturn(List.of(matching, distant));

        int flagged = ruleEngine.applyCriticalIncidentRule(incident);

        assertThat(flagged).isEqualTo(1);
        assertThat(matching.isFlaggedImmediate()).isTrue();
        assertThat(distant.isFlaggedImmediate()).isFalse();
        verify(distressRequestRepository).save(matching);
        verify(notificationDispatcher).dispatch(
                eq(NotificationType.CRITICAL_DISASTER_ALERT),
                eq("AUTHORITY"),
                anyString(),
                anyString()
        );
    }

    @Test
    void shouldFlagImmediateDistressIgnoresResolvedAndClosedIncidents() {
        DisasterIncident resolvedIncident = new DisasterIncident();
        resolvedIncident.setId(21L);
        resolvedIncident.setLocation("Ward 14");
        resolvedIncident.setSeverity(SeverityLevel.CRITICAL);
        resolvedIncident.setStatus(DisasterStatus.RESOLVED);

        DisasterIncident closedIncident = new DisasterIncident();
        closedIncident.setId(22L);
        closedIncident.setLocation("Ward 14");
        closedIncident.setSeverity(SeverityLevel.CRITICAL);
        closedIncident.setStatus(DisasterStatus.CLOSED);

        when(incidentRepository.findBySeverityOrderByCreatedAtDesc(SeverityLevel.CRITICAL))
                .thenReturn(List.of(resolvedIncident, closedIncident));

        assertThat(ruleEngine.shouldFlagImmediateDistress(UrgencyLevel.HIGH, "Ward 14", resolvedIncident)).isFalse();
        assertThat(ruleEngine.shouldFlagImmediateDistress(UrgencyLevel.MEDIUM, "Ward 14", closedIncident)).isFalse();

        DisasterIncident containedIncident = new DisasterIncident();
        containedIncident.setId(23L);
        containedIncident.setLocation("Ward 14");
        containedIncident.setSeverity(SeverityLevel.CRITICAL);
        containedIncident.setStatus(DisasterStatus.CONTAINED);

        assertThat(ruleEngine.shouldFlagImmediateDistress(UrgencyLevel.MEDIUM, "Ward 14", containedIncident)).isTrue();
        assertThat(ruleEngine.shouldFlagImmediateDistress(UrgencyLevel.CRITICAL, "Other Zone", null)).isTrue();

        assertThat(ruleEngine.applyCriticalIncidentRule(resolvedIncident)).isZero();
        assertThat(ruleEngine.applyCriticalIncidentRule(closedIncident)).isZero();
    }

    @Test
    void rejectsAllocationExceedingStockAndUsesOneDecimalRoundingConsistency() {
        ReliefResource resource = new ReliefResource();
        resource.setId(3L);
        resource.setName("Drinking Water");
        resource.setCategory(ResourceCategory.WATER);
        resource.setUnit("liters");
        resource.setWarehouseLocation("Depot A");
        resource.setInitialStock(2000);
        resource.setAvailableStock(399); // 19.95% -> rounds to 20.0% at 1 decimal place

        assertThatThrownBy(() -> ruleEngine.validateResourceAllocation(resource, 400))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Insufficient stock");

        // 399 / 2000 rounds to 20.0%, so low-stock alert must NOT fire
        assertThat(ruleEngine.evaluateLowStockAndNotify(resource)).isFalse();
        assertThat(resource.isLowStockAlertSent()).isFalse();

        // 398 / 2000 rounds to 19.9%, which is < 20.0% and triggers once
        resource.setAvailableStock(398);
        assertThat(ruleEngine.evaluateLowStockAndNotify(resource)).isTrue();
        assertThat(resource.isLowStockAlertSent()).isTrue();
        verify(notificationDispatcher).dispatch(
                eq(NotificationType.LOW_STOCK_WARNING),
                eq("RESOURCE_MANAGER"),
                anyString(),
                anyString()
        );
        verify(notificationDispatcher).dispatch(
                eq(NotificationType.LOW_STOCK_WARNING),
                eq("AUTHORITY"),
                anyString(),
                anyString()
        );

        // Subsequent evaluation does not re-send while flag is already set
        assertThat(ruleEngine.evaluateLowStockAndNotify(resource)).isFalse();
        verify(notificationDispatcher, times(2)).dispatch(eq(NotificationType.LOW_STOCK_WARNING), anyString(), anyString(), anyString());
    }

    @Test
    void deduplicatesNearCapacityAlertsAndBlocksFullOrClosedShelters() {
        Shelter shelter = new Shelter();
        shelter.setId(12L);
        shelter.setName("Central High School Relief Camp");
        shelter.setLocation("North Sector");
        shelter.setMaxCapacity(100);
        shelter.setCurrentOccupancy(85);
        shelter.setStatus(ShelterStatus.OPEN);

        // 85% -> triggers alert once and sets nearCapacityAlertSent
        assertThat(ruleEngine.evaluateShelterCapacityAfterCheckIn(shelter)).isTrue();
        assertThat(shelter.isNearCapacityAlertSent()).isTrue();
        assertThat(shelter.getStatus()).isEqualTo(ShelterStatus.OPEN);

        // 86% -> deduplicated, no second near-capacity alert
        shelter.setCurrentOccupancy(86);
        assertThat(ruleEngine.evaluateShelterCapacityAfterCheckIn(shelter)).isFalse();
        verify(notificationDispatcher, times(2)).dispatch(eq(NotificationType.SHELTER_CAPACITY_ALERT), anyString(), anyString(), anyString());

        // 100% -> marks FULL and sends full alert once
        shelter.setCurrentOccupancy(100);
        assertThat(ruleEngine.evaluateShelterCapacityAfterCheckIn(shelter)).isTrue();
        assertThat(shelter.getStatus()).isEqualTo(ShelterStatus.FULL);
        assertThat(ruleEngine.evaluateShelterCapacityAfterCheckIn(shelter)).isFalse();

        assertThatThrownBy(() -> ruleEngine.validateShelterCheckIn(shelter))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("100% capacity");

        // Explicit FULL status blocks even if occupancy < maxCapacity
        shelter.setCurrentOccupancy(50);
        shelter.setStatus(ShelterStatus.FULL);
        assertThatThrownBy(() -> ruleEngine.validateShelterCheckIn(shelter))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("FULL");

        shelter.setStatus(ShelterStatus.CLOSED);
        assertThatThrownBy(() -> ruleEngine.validateShelterCheckIn(shelter))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("CLOSED");
    }
}
