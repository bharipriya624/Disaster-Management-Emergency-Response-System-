package com.relief.disaster.repository;

import com.relief.disaster.entity.NotificationRecord;
import com.relief.disaster.entity.enums.NotificationType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRecordRepository extends JpaRepository<NotificationRecord, Long> {
    List<NotificationRecord> findAllByOrderByCreatedAtDesc();
    List<NotificationRecord> findByTargetRoleIgnoreCaseOrTargetRoleIgnoreCaseOrderByCreatedAtDesc(String targetRole, String allRole);
    List<NotificationRecord> findByTypeOrderByCreatedAtDesc(NotificationType type);
}
