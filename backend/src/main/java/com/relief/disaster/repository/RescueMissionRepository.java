package com.relief.disaster.repository;

import com.relief.disaster.entity.RescueMission;
import com.relief.disaster.entity.enums.MissionStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RescueMissionRepository extends JpaRepository<RescueMission, Long> {
    @Override
    @EntityGraph(attributePaths = {"distressRequest", "rescueTeam", "dispatchedBy"})
    Optional<RescueMission> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM RescueMission m WHERE m.id = :id")
    Optional<RescueMission> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"distressRequest", "rescueTeam", "dispatchedBy"})
    List<RescueMission> findAllByOrderByAssignedAtDesc();

    @EntityGraph(attributePaths = {"distressRequest", "rescueTeam", "dispatchedBy"})
    List<RescueMission> findByRescueTeamIdOrderByAssignedAtDesc(Long rescueTeamId);

    @EntityGraph(attributePaths = {"distressRequest", "rescueTeam", "dispatchedBy"})
    List<RescueMission> findByStatusOrderByAssignedAtDesc(MissionStatus status);

    @EntityGraph(attributePaths = {"distressRequest", "rescueTeam", "dispatchedBy"})
    List<RescueMission> findByRescueTeamIdAndStatusOrderByAssignedAtDesc(Long rescueTeamId, MissionStatus status);

    @EntityGraph(attributePaths = {"distressRequest", "rescueTeam", "dispatchedBy"})
    List<RescueMission> findByStatus(MissionStatus status);

    boolean existsByRescueTeamIdAndStatusNot(Long rescueTeamId, MissionStatus status);

    long countByStatus(MissionStatus status);

    @Query("SELECT m.assignedAt, m.completedAt FROM RescueMission m WHERE m.status = :status AND m.assignedAt IS NOT NULL AND m.completedAt IS NOT NULL")
    List<Object[]> findMissionTimestampsByStatus(@Param("status") MissionStatus status);
}
