package com.smartops.notificationservice.service;

import com.smartops.notificationservice.domain.EmailStatus;
import com.smartops.notificationservice.domain.Notification;
import com.smartops.notificationservice.domain.NotificationAttempt;
import com.smartops.notificationservice.repository.NotificationAttemptRepository;
import com.smartops.notificationservice.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Envoi d'UN email avec journal des tentatives. Une panne SMTP ne perd rien : la notification reste PENDING
 * avec une prochaine tentative planifiée (attente croissante) ; après 5 échecs elle passe en FAILED.
 */
@Service
public class EmailDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(EmailDeliveryService.class);

    private final NotificationRepository notifications;
    private final NotificationAttemptRepository attempts;
    private final EmailSender sender;

    public EmailDeliveryService(NotificationRepository notifications, NotificationAttemptRepository attempts,
                                EmailSender sender) {
        this.notifications = notifications;
        this.attempts = attempts;
        this.sender = sender;
    }

    @Transactional
    public void attempt(Long notificationId) {
        Notification notification = notifications.findById(notificationId).orElse(null);
        if (notification == null || notification.getEmailStatus() != EmailStatus.PENDING) {
            return;
        }
        Instant now = Instant.now();
        try {
            sender.send(notification.getRecipientEmail(), "[SmartOps] " + notification.getTitle(), notification.getBody());
            notification.markSent(now);
            attempts.save(new NotificationAttempt(notificationId, now, true, null));
        } catch (RuntimeException e) {
            String error = truncate(e.toString());
            attempts.save(new NotificationAttempt(notificationId, now, false, error));
            Optional<Duration> delay = EmailBackoff.delayAfterFailedAttempt(notification.getEmailAttempts() + 1);
            notification.recordFailure(error, delay.map(now::plus).orElse(null));
            log.warn("Envoi de l'email {} en échec (tentative {}) : {}{}", notificationId,
                    notification.getEmailAttempts(), error,
                    delay.isPresent() ? " — nouvelle tentative planifiée" : " — abandon définitif");
        }
    }

    private static String truncate(String text) {
        return text.length() > 500 ? text.substring(0, 500) : text;
    }
}
