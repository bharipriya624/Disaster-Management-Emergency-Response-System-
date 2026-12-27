package com.relief.disaster.repository;

import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.enums.ResourceCategory;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReliefResourceRepository extends JpaRepository<ReliefResource, Long> {
    List<ReliefResource> findAllByOrderByNameAsc();
    List<ReliefResource> findByCategoryOrderByNameAsc(ResourceCategory category);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReliefResource r WHERE r.id = :id")
    Optional<ReliefResource> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT COUNT(r) FROM ReliefResource r WHERE r.initialStock > 0 AND (r.availableStock * 2000L) < (r.initialStock * 399L)")
    long countLowStockResources();
}
