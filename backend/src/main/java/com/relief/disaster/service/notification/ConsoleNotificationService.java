package com.relief.disaster.service.notification;

import com.relief.disaster.dto.notification.NotificationDtos.NotificationCommand;
import com.relief.disaster.entity.NotificationRecord;
import com.relief.disaster.entity.enums.NotificationChannel;
import com.relief.disaster.repository.NotificationRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ConsoleNotificationService implements INotificationService {

    private static final Logger log = LoggerFactory.getLogger(ConsoleNotificationService.class);

    private final NotificationRecordRepository notificationRepository;

    public ConsoleNotificationService(NotificationRecordRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Override
    public NotificationChannel getChannel() {
        return NotificationChannel.CONSOLE;
    }

    @Override
    public NotificationRecord send(NotificationCommand command) {
        NotificationCommand safe = NotificationDispatcher.sanitize(command);
        log.warn("[EMERGENCY ALERT][{}][Role={}] {} - {}",
                safe.type(), safe.targetRole(), safe.title(), safe.message());

        NotificationRecord record = new NotificationRecord();
        record.setType(safe.type());
        record.setChannel(NotificationChannel.CONSOLE);
        record.setTargetRole(safe.targetRole());
        record.setTitle(safe.title());
        record.setMessage(safe.message());
        record.setDelivered(true);
        return notificationRepository.save(record);
    }
}
