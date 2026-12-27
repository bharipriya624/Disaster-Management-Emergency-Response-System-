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

        boolean triggered = ruleEngine.applyCycloneEarlyWarningRule(prediction);

        assertThat(triggered).isFalse();
        verify(notificationDispatcher, never()).dispatch(any(), anyString(), anyString(), anyString());
    }

    @Test
    void rejectsDuplicateActiveIncidentInOverlappingLocation() {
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
    void rejectsAllocationExceedingStockAndAlertsBelowTwentyPercent() {
        ReliefResource resource = new ReliefResource();
        resource.setId(3L);
        resource.setName("Drinking Water");
        resource.setCategory(ResourceCategory.WATER);
        resource.setUnit("liters");
        resource.setWarehouseLocation("Depot A");
        resource.setInitialStock(100);
        resource.setAvailableStock(18);

        assertThatThrownBy(() -> ruleEngine.validateResourceAllocation(resource, 25))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Insufficient stock");

        boolean alertSent = ruleEngine.evaluateLowStockAndNotify(resource);
        assertThat(alertSent).isTrue();
        assertThat(resource.isLowStockAlertSent()).isTrue();
        verify(notificationDispatcher).dispatch(
                eq(NotificationType.LOW_STOCK_WARNING),
                eq("RESOURCE_MANAGER"),
                anyString(),
                anyString()
        );
    }

    @Test
    void warnsAtEightyFivePercentAndBlocksAtFullShelterCapacity() {
        Shelter shelter = new Shelter();
        shelter.setId(12L);
        shelter.setName("Central High School Relief Camp");
        shelter.setLocation("North Sector");
        shelter.setMaxCapacity(10);
        shelter.setCurrentOccupancy(9);
        shelter.setStatus(ShelterStatus.OPEN);

        boolean warned = ruleEngine.evaluateShelterCapacityAfterCheckIn(shelter);
        assertThat(warned).isTrue();
        assertThat(shelter.getStatus()).isEqualTo(ShelterStatus.OPEN);

        shelter.setCurrentOccupancy(10);
        boolean fullAlert = ruleEngine.evaluateShelterCapacityAfterCheckIn(shelter);
        assertThat(fullAlert).isTrue();
        assertThat(shelter.getStatus()).isEqualTo(ShelterStatus.FULL);

        assertThatThrownBy(() -> ruleEngine.validateShelterCheckIn(shelter))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("100% capacity");
    }
}
