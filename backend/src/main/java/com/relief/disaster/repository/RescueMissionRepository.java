package com.relief.disaster.repository;

import com.relief.disaster.entity.RescueMission;
import com.relief.disaster.entity.enums.MissionStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RescueMissionRepository extends JpaRepository<RescueMission, Long> {
    List<RescueMission> findAllByOrderByAssignedAtDesc();
    List<RescueMission> findByRescueTeamIdOrderByAssignedAtDesc(Long rescueTeamId);
    List<RescueMission> findByStatus(MissionStatus status);
    long countByStatus(MissionStatus status);
}
