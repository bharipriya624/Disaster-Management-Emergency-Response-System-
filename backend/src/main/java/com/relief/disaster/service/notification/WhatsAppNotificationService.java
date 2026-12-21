package com.relief.disaster.service.notification;

import com.relief.disaster.dto.notification.NotificationDtos.NotificationCommand;
import com.relief.disaster.entity.NotificationRecord;
import com.relief.disaster.entity.enums.NotificationChannel;
import com.relief.disaster.repository.NotificationRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
public class WhatsAppNotificationService implements INotificationService {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppNotificationService.class);

    private final NotificationRecordRepository notificationRepository;

    public WhatsAppNotificationService(NotificationRecordRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Override
    public NotificationChannel getChannel() {
        return NotificationChannel.WHATSAPP;
    }

    @Override
    public NotificationRecord send(NotificationCommand command) {
        String formatted = "[" + command.type().name() + "] " + command.title() + " - " + command.message();
        String encoded = URLEncoder.encode(formatted, StandardCharsets.UTF_8);
        String whatsappUrl = "https://wa.me/?text=" + encoded;
        if (whatsappUrl.length() > 2000) {
            whatsappUrl = whatsappUrl.substring(0, 2000);
        }

        log.info("[WHATSAPP SHAREABLE ALERT][Role={}] {}", command.targetRole(), whatsappUrl);

        NotificationRecord record = new NotificationRecord();
        record.setType(command.type());
        record.setChannel(NotificationChannel.WHATSAPP);
        record.setTargetRole(command.targetRole());
        record.setTitle(command.title());
        record.setMessage(command.message());
        record.setWhatsappUrl(whatsappUrl);
        record.setDelivered(true);
        return notificationRepository.save(record);
    }
}
