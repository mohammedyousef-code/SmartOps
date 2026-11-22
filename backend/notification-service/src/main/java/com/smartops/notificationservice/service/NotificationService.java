package com.smartops.notificationservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartops.notificationservice.domain.Notification;
import com.smartops.notificationservice.domain.Recipient;
import com.smartops.notificationservice.repository.NotificationRepository;
import com.smartops.notificationservice.repository.RecipientRepository;
import com.smartops.notificationservice.support.EventEnvelope;
import com.smartops.notificationservice.support.InvalidEventException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Transforme un événement métier en notifications (une par destinataire), de façon idempotente. */
@Service
public class NotificationService {

    static final String CONSUMER = "notification-service.domain-events";

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private record Resolved(Long userId, String email, String name) {
    }

    private final RecipientRepository recipients;
    private final NotificationRepository notifications;
    private final IdempotencyService idempotency;

    public NotificationService(RecipientRepository recipients, NotificationRepository notifications,
                               IdempotencyService idempotency) {
        this.recipients = recipients;
        this.notifications = notifications;
        this.idempotency = idempotency;
    }

    /** @return le nombre de notifications créées (0 pour un doublon ou un événement sans notification). */
    @Transactional
    public int handle(EventEnvelope event) {
        if (!idempotency.markProcessed(event.eventId(), CONSUMER)) {
            log.info("Événement {} déjà traité, ignoré", event.eventId());
            return 0;
        }
        if ("NotificationRequested".equals(event.eventType())) {
            return handleDirectEmail(event);
        }
        Optional<NotificationComposer.Composed> composed = NotificationComposer.compose(event.eventType(), event.data());
        if (composed.isEmpty()) {
            return 0;
        }
        NotificationComposer.Composed c = composed.get();
        Instant now = Instant.now();
        List<Resolved> targets = resolve(c);
        for (Resolved target : targets) {
            String body = "Bonjour " + target.name() + ",\n\n" + c.body() + "\n\n— SmartOps";
            notifications.save(new Notification(target.userId(), target.email(), event.eventId(), c.type(),
                    c.title(), body, c.ticketId(), true, now));
        }
        log.info("{} -> {} notification(s) créée(s)", event.eventType(), targets.size());
        return targets.size();
    }

    /** Email direct (ex. mot de passe oublié) : pas de notification in-app, le corps est déjà complet. */
    private int handleDirectEmail(EventEnvelope event) {
        JsonNode d = event.data();
        String email = d.path("recipientEmail").asText("");
        String subject = d.path("subject").asText("");
        String body = d.path("body").asText("");
        if (email.isBlank() || subject.isBlank() || body.isBlank()) {
            throw new InvalidEventException("NotificationRequested incomplet (recipientEmail, subject, body)");
        }
        notifications.save(new Notification(null, email, event.eventId(), d.path("type").asText("DIRECT"),
                subject, body, null, false, Instant.now()));
        return 1;
    }

    private List<Resolved> resolve(NotificationComposer.Composed c) {
        Map<String, Resolved> byEmail = new LinkedHashMap<>();
        for (NotificationComposer.Target target : c.targets()) {
            if (target.role() != null) {
                recipients.findByRoleAndActiveTrue(target.role()).forEach(r -> add(byEmail, r));
            } else if (target.userId() != null) {
                Optional<Recipient> known = recipients.findById(target.userId());
                if (known.isPresent()) {
                    if (known.get().isActive()) {
                        add(byEmail, known.get());
                    }
                } else if (target.fallbackEmail() != null) {
                    // Copie locale pas encore à jour : on utilise l'email porté par l'événement
                    byEmail.putIfAbsent(key(target.fallbackEmail()),
                            new Resolved(target.userId(), target.fallbackEmail(), target.fallbackEmail()));
                } else {
                    log.warn("Destinataire {} inconnu (copie locale incomplète) : notification ignorée", target.userId());
                }
            }
        }
        // L'auteur de l'action n'est pas notifié de sa propre action
        return byEmail.values().stream()
                .filter(r -> c.actorId() == null || !c.actorId().equals(r.userId()))
                .toList();
    }

    private static void add(Map<String, Resolved> byEmail, Recipient r) {
        byEmail.putIfAbsent(key(r.getEmail()), new Resolved(r.getUserId(), r.getEmail(), r.getFullName()));
    }

    private static String key(String email) {
        return email.toLowerCase(Locale.ROOT);
    }
}
