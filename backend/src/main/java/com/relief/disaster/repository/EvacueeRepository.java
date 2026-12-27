package com.relief.disaster.repository;

import com.relief.disaster.entity.Evacuee;
import com.relief.disaster.entity.enums.TreatmentStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EvacueeRepository extends JpaRepository<Evacuee, Long> {
    @Override
    @EntityGraph(attributePaths = "shelter")
    Optional<Evacuee> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Evacuee e WHERE e.id = :id")
    Optional<Evacuee> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = "shelter")
    List<Evacuee> findByShelterIdOrderByCheckedInAtDesc(Long shelterId);

    @EntityGraph(attributePaths = "shelter")
    List<Evacuee> findAllByOrderByCheckedInAtDesc();

    @EntityGraph(attributePaths = "shelter")
    List<Evacuee> findByUrgencyOrderByCheckedInAtDesc(UrgencyLevel urgency);

    long countByCheckedOutFalseAndTreatmentStatusNotAndUrgencyIn(
            TreatmentStatus excludedStatus,
            Collection<UrgencyLevel> urgencies
    );
}
