package com.relief.disaster.repository;

import com.relief.disaster.entity.DisasterIncident;
import com.relief.disaster.entity.enums.DisasterStatus;
import com.relief.disaster.entity.enums.DisasterType;
import com.relief.disaster.entity.enums.SeverityLevel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface DisasterIncidentRepository extends JpaRepository<DisasterIncident, Long> {

    List<DisasterIncident> findAllByOrderByCreatedAtDesc();

    List<DisasterIncident> findByStatusOrderByCreatedAtDesc(DisasterStatus status);

    List<DisasterIncident> findBySeverityOrderByCreatedAtDesc(SeverityLevel severity);

    List<DisasterIncident> findByDisasterTypeAndStatusNotInAndCreatedAtAfter(
            DisasterType disasterType,
            Collection<DisasterStatus> excludedStatuses,
            Instant since
    );

    long countByStatus(DisasterStatus status);

    long countBySeverityAndStatus(SeverityLevel severity, DisasterStatus status);
}
