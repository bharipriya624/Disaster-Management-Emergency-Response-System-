package com.relief.disaster.service.audit;

import com.relief.disaster.dto.audit.AuditLogResponse;
import com.relief.disaster.entity.AuditLog;
import com.relief.disaster.repository.AuditLogRepository;
import com.relief.disaster.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public AuditLog recordCurrentActor(String action, String entityType, Long entityId, String details) {
        return record(
                SecurityUtils.currentActorEmail(),
                SecurityUtils.currentActorRole(),
                action,
                entityType,
                entityId,
                details
        );
    }

    @Transactional
    public AuditLog record(
            String actorEmail,
            String actorRole,
            String action,
            String entityType,
            Long entityId,
            String details
    ) {
        AuditLog log = new AuditLog();
        log.setActorEmail(truncate(actorEmail, 180));
        log.setActorRole(truncate(actorRole, 40));
        log.setAction(truncate(action, 100));
        log.setEntityType(truncate(entityType, 80));
        log.setEntityId(entityId);
        log.setDetails(truncate(details, 2000));
        return auditLogRepository.save(log);
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> listLogs(String entityType) {
        List<AuditLog> logs = (entityType != null && !entityType.isBlank())
                ? auditLogRepository.findByEntityTypeIgnoreCaseOrderByCreatedAtDesc(entityType.trim())
                : auditLogRepository.findAllByOrderByCreatedAtDesc();
        return logs.stream().map(this::toResponse).toList();
    }

    private AuditLogResponse toResponse(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getActorEmail(),
                log.getActorRole(),
                log.getAction(),
                log.getEntityType(),
                log.getEntityId(),
                log.getDetails(),
                log.getCreatedAt()
        );
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
