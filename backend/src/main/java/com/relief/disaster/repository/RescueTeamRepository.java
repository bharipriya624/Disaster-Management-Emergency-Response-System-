package com.relief.disaster.repository;

import com.relief.disaster.entity.RescueTeam;
import com.relief.disaster.entity.enums.RescueTeamStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RescueTeamRepository extends JpaRepository<RescueTeam, Long> {
    @Override
    @EntityGraph(attributePaths = "teamLead")
    Optional<RescueTeam> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM RescueTeam t WHERE t.id = :id")
    Optional<RescueTeam> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = "teamLead")
    List<RescueTeam> findAllByOrderByNameAsc();

    @EntityGraph(attributePaths = "teamLead")
    List<RescueTeam> findByStatusOrderByNameAsc(RescueTeamStatus status);

    boolean existsByNameIgnoreCase(String name);
    long countByStatus(RescueTeamStatus status);
}
