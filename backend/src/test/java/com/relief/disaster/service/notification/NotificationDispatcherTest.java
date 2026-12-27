package com.relief.disaster.service.notification;

import com.relief.disaster.dto.notification.NotificationDtos.NotificationCommand;
import com.relief.disaster.entity.NotificationRecord;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.NotificationChannel;
import com.relief.disaster.entity.enums.NotificationType;
import com.relief.disaster.entity.enums.Role;
import com.relief.disaster.repository.NotificationRecordRepository;
import com.relief.disaster.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationDispatcherTest {

    @Mock
    private NotificationRecordRepository notificationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender javaMailSender;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Test
    void clampsTitleMessageAndTargetRoleToSchemaBounds() {
        NotificationCommand raw = new NotificationCommand(
                NotificationType.CYCLONE_EARLY_WARNING,
                "R".repeat(65),
                "T".repeat(250),
                "M".repeat(2500),
                Set.of(NotificationChannel.CONSOLE)
        );

        NotificationCommand sanitized = NotificationDispatcher.sanitize(raw);

        assertThat(sanitized.targetRole()).hasSize(NotificationDispatcher.MAX_TARGET_ROLE_LENGTH);
        assertThat(sanitized.title()).hasSize(NotificationDispatcher.MAX_TITLE_LENGTH).endsWith("...");
        assertThat(sanitized.message()).hasSize(NotificationDispatcher.MAX_MESSAGE_LENGTH).endsWith("...");

        NotificationCommand blanks = NotificationDispatcher.sanitize(new NotificationCommand(
                null, "  ", "   ", null, null
        ));
        assertThat(blanks.type()).isEqualTo(NotificationType.GENERAL_ALERT);
        assertThat(blanks.targetRole()).isEqualTo("ALL");
        assertThat(blanks.title()).isEqualTo("Emergency Alert");
        assertThat(blanks.message()).isEmpty();

        // Duplicate channel implementations do not break dispatcher construction and dispatch sanitizes
        ConsoleNotificationService console1 = new ConsoleNotificationService(notificationRepository);
        ConsoleNotificationService console2 = new ConsoleNotificationService(notificationRepository);
        when(notificationRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationDispatcher dispatcher = new NotificationDispatcher(List.of(console1, console2), notificationRepository);
        List<NotificationRecord> records = dispatcher.dispatch(raw);

        assertThat(records).hasSize(1);
        assertThat(records.getFirst().getTargetRole()).hasSize(40);
        assertThat(records.getFirst().getTitle()).hasSize(200);
        assertThat(records.getFirst().getMessage()).hasSize(2000);
    }

    @Test
    void whatsappUrlBoundingNeverExceeds2000CharsOrSplitsPercentEscapes() {
        // Multi-byte UTF-8 characters expand to %XX%XX%XX%XX per emoji/code point
        String longUnicodeText = ("Alert 🌊 & Sector #14 / Evacuation! ").repeat(120);
        String url = WhatsAppNotificationService.buildBoundedWhatsappUrl(longUnicodeText);

        assertThat(url).startsWith("https://wa.me/?text=");
        assertThat(url.length()).isLessThanOrEqualTo(2000);
        assertThat(url).endsWith("...");

        String encodedQuery = url.substring("https://wa.me/?text=".length());
        String decoded = URLDecoder.decode(encodedQuery, StandardCharsets.UTF_8);
        assertThat(decoded).endsWith("...");
        assertThat(decoded).doesNotContain("\uFFFD");

        // Service send() clamps and persists bounded URL
        when(notificationRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        WhatsAppNotificationService whatsappService = new WhatsAppNotificationService(notificationRepository);
        NotificationRecord saved = whatsappService.send(new NotificationCommand(
                NotificationType.CRITICAL_DISASTER_ALERT,
                "RESCUE_LEAD",
                "Title",
                "🌊".repeat(900),
                Set.of(NotificationChannel.WHATSAPP)
        ));
        assertThat(saved.getWhatsappUrl().length()).isLessThanOrEqualTo(2000);
        assertThat(saved.isDelivered()).isTrue();
    }

    @Test
    void emailNotificationServiceSendsViaBccWithDeduplicatedRecipientsAndUpdatesDeliveryFlag() {
        User u1 = new User();
        u1.setEmail("auth1@relief.org");
        u1.setRole(Role.AUTHORITY);
        User u2 = new User();
        u2.setEmail("auth1@relief.org"); // duplicate email
        u2.setRole(Role.AUTHORITY);
        User u3 = new User();
        u3.setEmail("auth2@relief.org");
        u3.setRole(Role.AUTHORITY);

        when(notificationRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> {
            NotificationRecord r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId(88L);
            }
            return r;
        });
        when(mailSenderProvider.getIfAvailable()).thenReturn(javaMailSender);
        when(userRepository.findByRole(Role.AUTHORITY)).thenReturn(List.of(u1, u2, u3));

        EmailNotificationService emailService = new EmailNotificationService(
                notificationRepository,
                userRepository,
                mailSenderProvider,
                eventPublisher,
                "ops@relief.org"
        );

        NotificationRecord initial = emailService.send(new NotificationCommand(
                NotificationType.CRITICAL_DISASTER_ALERT,
                "AUTHORITY",
                "Coastal Surge",
                "Evacuate low-lying wards immediately.",
                Set.of(NotificationChannel.EMAIL)
        ));
        assertThat(initial.isDelivered()).isFalse();

        ArgumentCaptor<EmailNotificationService.EmailAlertEvent> eventCaptor =
                ArgumentCaptor.forClass(EmailNotificationService.EmailAlertEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        EmailNotificationService.EmailAlertEvent event = eventCaptor.getValue();
        assertThat(event.recipients()).containsExactly("auth1@relief.org", "auth2@relief.org");

        when(notificationRepository.findById(88L)).thenReturn(Optional.of(initial));
        emailService.onEmailAlert(event);

        ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(javaMailSender).send(mailCaptor.capture());
        SimpleMailMessage sentMail = mailCaptor.getValue();

        assertThat(sentMail.getTo()).isNullOrEmpty();
        assertThat(sentMail.getBcc()).containsExactly("auth1@relief.org", "auth2@relief.org");
        assertThat(sentMail.getFrom()).isEqualTo("ops@relief.org");
        assertThat(sentMail.getSubject()).isEqualTo("[Emergency Alert] Coastal Surge");
        assertThat(initial.isDelivered()).isTrue();

        // SMTP send failure is caught cleanly without marking delivered
        NotificationRecord failedRec = new NotificationRecord();
        failedRec.setId(89L);
        failedRec.setDelivered(false);
        doThrow(new MailSendException("SMTP down")).when(javaMailSender).send(any(SimpleMailMessage.class));
        emailService.onEmailAlert(new EmailNotificationService.EmailAlertEvent(
                89L, "ops@relief.org", List.of("auth2@relief.org"), "Subj", "Body"
        ));
        verify(notificationRepository, never()).findById(89L);
        assertThat(failedRec.isDelivered()).isFalse();
    }
}
