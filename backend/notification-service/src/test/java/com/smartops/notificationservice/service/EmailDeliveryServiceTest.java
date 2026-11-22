package com.smartops.notificationservice.service;

import com.smartops.notificationservice.domain.EmailStatus;
import com.smartops.notificationservice.domain.Notification;
import com.smartops.notificationservice.domain.NotificationAttempt;
import com.smartops.notificationservice.repository.NotificationAttemptRepository;
import com.smartops.notificationservice.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailDeliveryServiceTest {

    @Mock
    NotificationRepository notifications;
    @Mock
    NotificationAttemptRepository attempts;
    @Mock
    EmailSender sender;

    EmailDeliveryService service;

    @BeforeEach
    void setUp() {
        service = new EmailDeliveryService(notifications, attempts, sender);
    }

    private Notification pending() {
        Notification n = new Notification(10L, "sara@x.com", "cccccccc-0000-0000-0000-000000000001", "TICKET_CREATED",
                "Nouveau ticket", "Corps du message", 42L, true, Instant.now());
        when(notifications.findById(5L)).thenReturn(Optional.of(n));
        return n;
    }

    @Test
    void successfulSendMarksTheNotificationAsSent() {
        Notification n = pending();

        service.attempt(5L);

        assertThat(n.getEmailStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(n.getSentAt()).isNotNull();
        verify(sender).send("sara@x.com", "[SmartOps] Nouveau ticket", "Corps du message");
        verify(attempts).save(any(NotificationAttempt.class));
    }

    @Test
    void smtpFailureKeepsTheNotificationPendingAndSchedulesARetry() {
        Notification n = pending();
        doThrow(new RuntimeException("Connection refused")).when(sender).send(any(), any(), any());

        service.attempt(5L);

        assertThat(n.getEmailStatus()).isEqualTo(EmailStatus.PENDING);
        assertThat(n.getEmailAttempts()).isEqualTo(1);
        assertThat(n.getNextAttemptAt()).isAfter(Instant.now().plusSeconds(20));
        assertThat(n.getLastError()).contains("Connection refused");
    }

    @Test
    void givesUpAfterFiveFailures() {
        Notification n = pending();
        doThrow(new RuntimeException("SMTP down")).when(sender).send(any(), any(), any());

        for (int i = 0; i < EmailBackoff.MAX_ATTEMPTS; i++) {
            service.attempt(5L);
        }

        assertThat(n.getEmailStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(n.getEmailAttempts()).isEqualTo(5);
        assertThat(n.getNextAttemptAt()).isNull();
        verify(attempts, times(5)).save(any(NotificationAttempt.class));
    }

    @Test
    void alreadySentOrUnknownNotificationsAreNotSentAgain() {
        Notification n = pending();
        n.markSent(Instant.now());

        service.attempt(5L);
        service.attempt(404L);

        verify(sender, never()).send(any(), any(), any());
    }
}
