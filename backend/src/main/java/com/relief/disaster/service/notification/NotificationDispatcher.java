package com.relief.disaster.service.notification;

import com.relief.disaster.dto.notification.NotificationDtos.NotificationCommand;
import com.relief.disaster.dto.notification.NotificationDtos.NotificationResponse;
import com.relief.disaster.entity.NotificationRecord;
import com.relief.disaster.entity.enums.NotificationChannel;
import com.relief.disaster.entity.enums.NotificationType;
import com.relief.disaster.repository.NotificationRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class NotificationDispatcher {

    static final int MAX_TARGET_ROLE_LENGTH = 40;
    static final int MAX_TITLE_LENGTH = 200;
    static final int MAX_MESSAGE_LENGTH = 2000;

    private static final Set<NotificationChannel> DEFAULT_CHANNELS = EnumSet.of(
            NotificationChannel.CONSOLE,
            NotificationChannel.WHATSAPP,
            NotificationChannel.EMAIL
    );

    private final Map<NotificationChannel, INotificationService> channelHandlers;
    private final NotificationRecordRepository notificationRepository;

    public NotificationDispatcher(
            List<INotificationService> services,
            NotificationRecordRepository notificationRepository
    ) {
        this.channelHandlers = services.stream()
                .collect(Collectors.toMap(
                        INotificationService::getChannel,
                        Function.identity(),
                        (first, second) -> first
                ));
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public List<NotificationRecord> dispatch(NotificationType type, String targetRole, String title, String message) {
        return dispatch(new NotificationCommand(type, targetRole, title, message, DEFAULT_CHANNELS));
    }

    @Transactional
    public List<NotificationRecord> dispatch(NotificationCommand command) {
        NotificationCommand sanitized = sanitize(command);
        Set<NotificationChannel> targets = (sanitized.channels() == null || sanitized.channels().isEmpty())
                ? DEFAULT_CHANNELS
                : sanitized.channels();

        return targets.stream()
                .map(channelHandlers::get)
                .filter(handler -> handler != null)
                .map(handler -> handler.send(sanitized))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> listAll(NotificationType type) {
        List<NotificationRecord> records = (type != null)
                ? notificationRepository.findByTypeOrderByCreatedAtDesc(type)
                : notificationRepository.findAllByOrderByCreatedAtDesc();
        return records.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> listForRole(String role) {
        return notificationRepository
                .findByTargetRoleIgnoreCaseOrTargetRoleIgnoreCaseOrderByCreatedAtDesc(role, "ALL")
                .stream()
                .map(this::toResponse)
                .toList();
    }

    static NotificationCommand sanitize(NotificationCommand command) {
        String rawRole = command.targetRole();
        String safeRole = (rawRole == null || rawRole.isBlank()) ? "ALL" : rawRole.trim();
        if (safeRole.length() > MAX_TARGET_ROLE_LENGTH) {
            safeRole = safeRole.substring(0, MAX_TARGET_ROLE_LENGTH);
        }

        String rawTitle = command.title();
        String safeTitle = (rawTitle == null || rawTitle.isBlank())
                ? "Emergency Alert"
                : clampWithEllipsis(rawTitle.trim(), MAX_TITLE_LENGTH);

        String rawMessage = command.message();
        String safeMessage = rawMessage == null
                ? ""
                : clampWithEllipsis(rawMessage.trim(), MAX_MESSAGE_LENGTH);

        NotificationType type = command.type() != null ? command.type() : NotificationType.GENERAL_ALERT;
        return new NotificationCommand(type, safeRole, safeTitle, safeMessage, command.channels());
    }

    private static String clampWithEllipsis(String value, int maxLen) {
        if (value.length() <= maxLen) {
            return value;
        }
        return maxLen > 3 ? value.substring(0, maxLen - 3) + "..." : value.substring(0, maxLen);
    }

    private NotificationResponse toResponse(NotificationRecord record) {
        return new NotificationResponse(
                record.getId(),
                record.getType(),
                record.getChannel(),
                record.getTargetRole(),
                record.getTitle(),
                record.getMessage(),
                record.getWhatsappUrl(),
                record.isDelivered(),
                record.getCreatedAt()
        );
    }
}
