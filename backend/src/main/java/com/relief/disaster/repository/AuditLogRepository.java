package com.relief.disaster.repository;

import com.relief.disaster.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findAllByOrderByCreatedAtDesc();
    List<AuditLog> findByEntityTypeIgnoreCaseOrderByCreatedAtDesc(String entityType);
    List<AuditLog> findByActorEmailIgnoreCaseOrderByCreatedAtDesc(String actorEmail);
}
