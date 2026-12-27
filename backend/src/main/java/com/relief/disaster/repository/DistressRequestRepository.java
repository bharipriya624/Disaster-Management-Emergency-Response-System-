package com.relief.disaster.repository;

import com.relief.disaster.entity.DistressRequest;
import com.relief.disaster.entity.enums.DistressStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DistressRequestRepository extends JpaRepository<DistressRequest, Long> {

    List<DistressRequest> findAllByOrderByFlaggedImmediateDescCreatedAtDesc();

    List<DistressRequest> findByStatusOrderByFlaggedImmediateDescCreatedAtDesc(DistressStatus status);

    List<DistressRequest> findByDisasterIncidentIdAndStatus(Long disasterIncidentId, DistressStatus status);

    List<DistressRequest> findByStatus(DistressStatus status);

    long countByStatus(DistressStatus status);

    long countByFlaggedImmediateTrueAndStatus(DistressStatus status);
}
