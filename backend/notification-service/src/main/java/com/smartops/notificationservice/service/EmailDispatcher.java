package com.smartops.notificationservice.service;

import com.smartops.notificationservice.domain.EmailStatus;
import com.smartops.notificationservice.domain.Notification;
import com.smartops.notificationservice.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/** Envoie périodiquement les emails dus. Découple la consommation RabbitMQ de la disponibilité du SMTP. */
@Component
public class EmailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(EmailDispatcher.class);

    private final NotificationRepository notifications;
    private final EmailDeliveryService delivery;

    public EmailDispatcher(NotificationRepository notifications, EmailDeliveryService delivery) {
        this.notifications = notifications;
        this.delivery = delivery;
    }

    @Scheduled(fixedDelayString = "${smartops.mail.dispatch-interval-ms:5000}", initialDelay = 10000)
    public void dispatch() {
        List<Notification> due = notifications
                .findTop20ByEmailStatusAndNextAttemptAtBeforeOrderByIdAsc(EmailStatus.PENDING, Instant.now());
        for (Notification notification : due) {
            try {
                delivery.attempt(notification.getId());
            } catch (Exception e) {
                log.error("Erreur inattendue lors de l'envoi de la notification {}", notification.getId(), e);
            }
        }
    }
}
