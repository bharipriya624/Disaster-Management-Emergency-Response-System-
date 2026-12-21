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
                .collect(Collectors.toMap(INotificationService::getChannel, Function.identity()));
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public List<NotificationRecord> dispatch(NotificationType type, String targetRole, String title, String message) {
        return dispatch(new NotificationCommand(type, targetRole, title, message, DEFAULT_CHANNELS));
    }

    @Transactional
    public List<NotificationRecord> dispatch(NotificationCommand command) {
        Set<NotificationChannel> targets = (command.channels() == null || command.channels().isEmpty())
                ? DEFAULT_CHANNELS
                : command.channels();

        return targets.stream()
                .map(channelHandlers::get)
                .filter(handler -> handler != null)
                .map(handler -> handler.send(command))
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
