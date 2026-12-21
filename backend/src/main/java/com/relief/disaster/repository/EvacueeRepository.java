package com.relief.disaster.repository;

import com.relief.disaster.entity.Evacuee;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvacueeRepository extends JpaRepository<Evacuee, Long> {
    List<Evacuee> findByShelterIdOrderByCheckedInAtDesc(Long shelterId);
    List<Evacuee> findAllByOrderByCheckedInAtDesc();
}
