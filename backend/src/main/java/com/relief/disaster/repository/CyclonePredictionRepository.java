package com.relief.disaster.repository;

import com.relief.disaster.entity.CyclonePrediction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CyclonePredictionRepository extends JpaRepository<CyclonePrediction, Long> {
    List<CyclonePrediction> findByActiveTrueOrderByCreatedAtDesc();
    List<CyclonePrediction> findAllByOrderByCreatedAtDesc();
    List<CyclonePrediction> findByActiveTrueAndRegionContainingIgnoreCaseOrderByCreatedAtDesc(String region);
}
