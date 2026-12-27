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
    private static final String WHATSAPP_URL_PREFIX = "https://wa.me/?text=";
    private static final int MAX_WHATSAPP_URL_LENGTH = 2000;
    private static final int MAX_ENCODED_QUERY_LENGTH = MAX_WHATSAPP_URL_LENGTH - WHATSAPP_URL_PREFIX.length();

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
        NotificationCommand safe = NotificationDispatcher.sanitize(command);
        String formatted = "[" + safe.type().name() + "] " + safe.title() + " - " + safe.message();
        String whatsappUrl = buildBoundedWhatsappUrl(formatted);

        log.info("[WHATSAPP SHAREABLE ALERT][Role={}] {}", safe.targetRole(), whatsappUrl);

        NotificationRecord record = new NotificationRecord();
        record.setType(safe.type());
        record.setChannel(NotificationChannel.WHATSAPP);
        record.setTargetRole(safe.targetRole());
        record.setTitle(safe.title());
        record.setMessage(safe.message());
        record.setWhatsappUrl(whatsappUrl);
        record.setDelivered(true);
        return notificationRepository.save(record);
    }

    static String buildBoundedWhatsappUrl(String rawText) {
        String text = rawText == null ? "" : rawText;
        String fullEncoded = URLEncoder.encode(text, StandardCharsets.UTF_8);
        if (fullEncoded.length() <= MAX_ENCODED_QUERY_LENGTH) {
            return WHATSAPP_URL_PREFIX + fullEncoded;
        }

        // Encode per Unicode code point so URL escapes (%XX) and surrogate pairs are never split mid-sequence.
        int budget = MAX_ENCODED_QUERY_LENGTH - 3;
        StringBuilder encoded = new StringBuilder(MAX_ENCODED_QUERY_LENGTH);
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            int charCount = Character.charCount(cp);
            String cpEncoded = URLEncoder.encode(text.substring(i, i + charCount), StandardCharsets.UTF_8);
            if (encoded.length() + cpEncoded.length() > budget) {
                break;
            }
            encoded.append(cpEncoded);
            i += charCount;
        }
        encoded.append("...");
        return WHATSAPP_URL_PREFIX + encoded;
    }
}
