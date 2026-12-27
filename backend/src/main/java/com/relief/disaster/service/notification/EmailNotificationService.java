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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

@Service
public class EmailNotificationService implements INotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    public record EmailAlertEvent(
            Long notificationId,
            String fromAddress,
            List<String> recipients,
            String subject,
            String body
    ) {
    }

    private final NotificationRecordRepository notificationRepository;
    private final UserRepository userRepository;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectProvider<PlatformTransactionManager> transactionManagerProvider;
    private final String fromAddress;

    public EmailNotificationService(
            NotificationRecordRepository notificationRepository,
            UserRepository userRepository,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            ApplicationEventPublisher eventPublisher,
            String fromAddress
    ) {
        this(notificationRepository, userRepository, mailSenderProvider, eventPublisher, null, fromAddress);
    }

    @Autowired
    public EmailNotificationService(
            NotificationRecordRepository notificationRepository,
            UserRepository userRepository,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            ApplicationEventPublisher eventPublisher,
            ObjectProvider<PlatformTransactionManager> transactionManagerProvider,
            @Value("${spring.mail.username:no-reply@disaster-relief.local}") String fromAddress
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.mailSenderProvider = mailSenderProvider;
        this.eventPublisher = eventPublisher;
        this.transactionManagerProvider = transactionManagerProvider;
        this.fromAddress = (fromAddress == null || fromAddress.isBlank())
                ? "no-reply@disaster-relief.local"
                : fromAddress.trim();
    }

    @Override
    public NotificationChannel getChannel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public NotificationRecord send(NotificationCommand command) {
        NotificationCommand safe = NotificationDispatcher.sanitize(command);

        NotificationRecord record = new NotificationRecord();
        record.setType(safe.type());
        record.setChannel(NotificationChannel.EMAIL);
        record.setTargetRole(safe.targetRole());
        record.setTitle(safe.title());
        record.setMessage(safe.message());
        record.setDelivered(false);
        NotificationRecord saved = notificationRepository.save(record);

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.debug("SMTP JavaMailSender not configured; persisting EMAIL notification record without SMTP dispatch.");
            return saved;
        }

        List<String> recipients = resolveRecipients(safe.targetRole());
        if (recipients.isEmpty()) {
            log.debug("No recipient users found for targetRole={}; skipping SMTP send.", safe.targetRole());
            return saved;
        }

        eventPublisher.publishEvent(new EmailAlertEvent(
                saved.getId(),
                fromAddress,
                recipients,
                "[Emergency Alert] " + safe.title(),
                safe.message()
        ));
        return saved;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEmailAlert(EmailAlertEvent event) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || event.recipients() == null || event.recipients().isEmpty()) {
            return;
        }

        try {
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(event.fromAddress());
            mail.setBcc(event.recipients().toArray(String[]::new));
            mail.setSubject(event.subject());
            mail.setText(event.body());
            mailSender.send(mail);
            markDelivered(event.notificationId());
        } catch (Exception ex) {
            log.warn("Failed to send SMTP email alert for notificationId={} ({})",
                    event.notificationId(), ex.getClass().getSimpleName());
        }
    }

    private void markDelivered(Long notificationId) {
        if (notificationId == null) {
            return;
        }
        PlatformTransactionManager txManager = transactionManagerProvider != null
                ? transactionManagerProvider.getIfAvailable()
                : null;
        if (txManager != null) {
            TransactionTemplate tx = new TransactionTemplate(txManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            tx.executeWithoutResult(status -> updateDeliveredFlag(notificationId));
        } else {
            updateDeliveredFlag(notificationId);
        }
    }

    private void updateDeliveredFlag(Long notificationId) {
        notificationRepository.findById(notificationId).ifPresent(rec -> {
            rec.setDelivered(true);
            notificationRepository.save(rec);
        });
    }

    private List<String> resolveRecipients(String targetRole) {
        if ("ALL".equalsIgnoreCase(targetRole)) {
            return userRepository.findAll().stream()
                    .map(User::getEmail)
                    .filter(email -> email != null && !email.isBlank())
                    .distinct()
                    .toList();
        }
        try {
            Role role = Role.valueOf(targetRole.toUpperCase());
            return userRepository.findByRole(role).stream()
                    .map(User::getEmail)
                    .filter(email -> email != null && !email.isBlank())
                    .distinct()
                    .toList();
        } catch (IllegalArgumentException ex) {
            return List.of();
        }
    }
}
