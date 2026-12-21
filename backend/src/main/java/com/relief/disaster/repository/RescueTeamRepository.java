package com.relief.disaster.repository;

import com.relief.disaster.entity.RescueTeam;
import com.relief.disaster.entity.enums.RescueTeamStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RescueTeamRepository extends JpaRepository<RescueTeam, Long> {
    List<RescueTeam> findAllByOrderByNameAsc();
    List<RescueTeam> findByStatusOrderByNameAsc(RescueTeamStatus status);
    boolean existsByNameIgnoreCase(String name);
    long countByStatus(RescueTeamStatus status);
}
