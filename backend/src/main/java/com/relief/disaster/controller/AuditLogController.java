package com.relief.disaster.controller;

import com.relief.disaster.dto.audit.AuditLogResponse;
import com.relief.disaster.service.audit.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/audit-logs")
@Tag(name = "Audit Logs", description = "System-wide operational audit trail for disaster authorities")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @PreAuthorize("hasRole('AUTHORITY')")
    @Operation(summary = "List audit logs (optionally filtered by entityType)")
    public ResponseEntity<List<AuditLogResponse>> listLogs(
            @RequestParam(required = false) String entityType
    ) {
        return ResponseEntity.ok(auditLogService.listLogs(entityType));
    }
}
