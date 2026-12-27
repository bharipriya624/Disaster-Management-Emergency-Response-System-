package com.relief.disaster.controller;

import com.relief.disaster.dto.notification.NotificationDtos.NotificationResponse;
import com.relief.disaster.entity.enums.NotificationType;
import com.relief.disaster.security.AppUserPrincipal;
import com.relief.disaster.service.notification.NotificationDispatcher;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Early-warning broadcasts and role-targeted emergency alerts")
public class NotificationController {

    private final NotificationDispatcher notificationDispatcher;

    public NotificationController(NotificationDispatcher notificationDispatcher) {
        this.notificationDispatcher = notificationDispatcher;
    }

    @GetMapping
    @PreAuthorize("hasRole('AUTHORITY')")
    @Operation(summary = "List all dispatched notifications across channels")
    public ResponseEntity<List<NotificationResponse>> listAll(
            @RequestParam(required = false) NotificationType type
    ) {
        return ResponseEntity.ok(notificationDispatcher.listAll(type));
    }

    @GetMapping("/my-role")
    @Operation(summary = "Get notifications targeted to the current user's role or ALL")
    public ResponseEntity<List<NotificationResponse>> listForMyRole(
            @AuthenticationPrincipal AppUserPrincipal principal
    ) {
        if (principal == null) {
            throw new AuthenticationCredentialsNotFoundException("Authenticated user principal is required");
        }
        return ResponseEntity.ok(notificationDispatcher.listForRole(principal.getRole().name()));
    }
}
