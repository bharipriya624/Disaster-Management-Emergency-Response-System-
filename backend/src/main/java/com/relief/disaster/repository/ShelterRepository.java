package com.relief.disaster.repository;

import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.enums.ShelterStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShelterRepository extends JpaRepository<Shelter, Long> {
    List<Shelter> findAllByOrderByNameAsc();
    List<Shelter> findByStatusOrderByNameAsc(ShelterStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Shelter s WHERE s.id = :id")
    Optional<Shelter> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT COALESCE(SUM(s.maxCapacity), 0L) FROM Shelter s")
    long sumMaxCapacity();

    @Query("SELECT COALESCE(SUM(s.currentOccupancy), 0L) FROM Shelter s")
    long sumCurrentOccupancy();

    @Query("SELECT COUNT(s) FROM Shelter s WHERE s.maxCapacity > 0 AND (s.currentOccupancy * 2000L) >= (s.maxCapacity * 1699L)")
    long countNearFullShelters();
}
