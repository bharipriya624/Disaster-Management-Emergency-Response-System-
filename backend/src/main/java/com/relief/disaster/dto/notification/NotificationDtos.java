package com.relief.disaster.dto.notification;

import com.relief.disaster.entity.enums.NotificationChannel;
import com.relief.disaster.entity.enums.NotificationType;

import java.time.Instant;
import java.util.Set;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationCommand(
            NotificationType type,
            String targetRole,
            String title,
            String message,
            Set<NotificationChannel> channels
    ) {
    }

    public record NotificationResponse(
            Long id,
            NotificationType type,
            NotificationChannel channel,
            String targetRole,
            String title,
            String message,
            String whatsappUrl,
            boolean delivered,
            Instant createdAt
    ) {
    }
}
