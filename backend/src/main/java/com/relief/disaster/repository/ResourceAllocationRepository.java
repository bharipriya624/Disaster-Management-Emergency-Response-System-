package com.relief.disaster.repository;

import com.relief.disaster.entity.ResourceAllocation;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResourceAllocationRepository extends JpaRepository<ResourceAllocation, Long> {
    @EntityGraph(attributePaths = {"resource", "shelter", "allocatedBy"})
    List<ResourceAllocation> findAllByOrderByAllocatedAtDesc();

    @EntityGraph(attributePaths = {"resource", "shelter", "allocatedBy"})
    List<ResourceAllocation> findByShelterIdOrderByAllocatedAtDesc(Long shelterId);
}
