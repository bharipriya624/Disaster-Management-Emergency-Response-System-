package com.relief.disaster.repository;

import com.relief.disaster.entity.ResourceAllocation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResourceAllocationRepository extends JpaRepository<ResourceAllocation, Long> {
    List<ResourceAllocation> findAllByOrderByAllocatedAtDesc();
    List<ResourceAllocation> findByShelterIdOrderByAllocatedAtDesc(Long shelterId);
}
