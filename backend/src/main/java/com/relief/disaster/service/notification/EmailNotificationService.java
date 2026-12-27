package com.relief.disaster.service.notification;

import com.relief.disaster.dto.notification.NotificationDtos.NotificationCommand;
import com.relief.disaster.entity.NotificationRecord;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.NotificationChannel;
import com.relief.disaster.entity.enums.Role;
import com.relief.disaster.repository.NotificationRecordRepository;
import com.relief.disaster.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EmailNotificationService implements INotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final NotificationRecordRepository notificationRepository;
    private final UserRepository userRepository;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String fromAddress;

    public EmailNotificationService(
            NotificationRecordRepository notificationRepository,
            UserRepository userRepository,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.username:no-reply@disaster-relief.local}") String fromAddress
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.mailSenderProvider = mailSenderProvider;
        this.fromAddress = fromAddress;
    }

    @Override
    public NotificationChannel getChannel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public NotificationRecord send(NotificationCommand command) {
        boolean delivered = trySendEmail(command);

        NotificationRecord record = new NotificationRecord();
        record.setType(command.type());
        record.setChannel(NotificationChannel.EMAIL);
        record.setTargetRole(command.targetRole());
        record.setTitle(command.title());
        record.setMessage(command.message());
        record.setDelivered(delivered);
        return notificationRepository.save(record);
    }

    private boolean trySendEmail(NotificationCommand command) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.debug("SMTP JavaMailSender not configured; persisting EMAIL notification record without SMTP dispatch.");
            return false;
        }

        List<String> recipients = resolveRecipients(command.targetRole());
        if (recipients.isEmpty()) {
            log.debug("No recipient users found for targetRole={}; skipping SMTP send.", command.targetRole());
            return false;
        }

        try {
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(fromAddress);
            mail.setTo(recipients.toArray(String[]::new));
            mail.setSubject("[Emergency Alert] " + command.title());
            mail.setText(command.message());
            mailSender.send(mail);
            return true;
        } catch (Exception ex) {
            log.warn("Failed to send SMTP email alert for title='{}': {}", command.title(), ex.getMessage());
            return false;
        }
    }

    private List<String> resolveRecipients(String targetRole) {
        if ("ALL".equalsIgnoreCase(targetRole)) {
            return userRepository.findAll().stream().map(User::getEmail).toList();
        }
        try {
            Role role = Role.valueOf(targetRole.toUpperCase());
            return userRepository.findByRole(role).stream().map(User::getEmail).toList();
        } catch (IllegalArgumentException ex) {
            return List.of();
        }
    }
}
