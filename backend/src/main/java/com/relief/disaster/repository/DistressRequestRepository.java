package com.relief.disaster.repository;

import com.relief.disaster.entity.DistressRequest;
import com.relief.disaster.entity.enums.DistressStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DistressRequestRepository extends JpaRepository<DistressRequest, Long> {

    @Override
    @EntityGraph(attributePaths = {"disasterIncident", "reporter"})
    Optional<DistressRequest> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DistressRequest d WHERE d.id = :id")
    Optional<DistressRequest> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"disasterIncident", "reporter"})
    List<DistressRequest> findAllByOrderByFlaggedImmediateDescCreatedAtDesc();

    @EntityGraph(attributePaths = {"disasterIncident", "reporter"})
    List<DistressRequest> findByStatusOrderByFlaggedImmediateDescCreatedAtDesc(DistressStatus status);

    @EntityGraph(attributePaths = {"disasterIncident", "reporter"})
    List<DistressRequest> findByReporterIdOrderByCreatedAtDesc(Long reporterId);

    @EntityGraph(attributePaths = {"disasterIncident", "reporter"})
    List<DistressRequest> findByDisasterIncidentIdAndStatus(Long disasterIncidentId, DistressStatus status);

    @EntityGraph(attributePaths = "disasterIncident")
    List<DistressRequest> findByStatus(DistressStatus status);

    long countByStatus(DistressStatus status);

    long countByFlaggedImmediateTrueAndStatus(DistressStatus status);
}
