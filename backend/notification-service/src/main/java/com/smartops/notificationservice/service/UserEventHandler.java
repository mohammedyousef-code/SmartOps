package com.smartops.notificationservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartops.notificationservice.domain.Recipient;
import com.smartops.notificationservice.repository.RecipientRepository;
import com.smartops.notificationservice.support.EventEnvelope;
import com.smartops.notificationservice.support.InvalidEventException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maintient la copie locale des destinataires à partir des événements user.* : le notification-service
 * n'appelle jamais le user-service. Un événement plus ancien que l'état déjà connu est ignoré.
 */
@Service
public class UserEventHandler {

    static final String CONSUMER = "notification-service.user-events";

    private static final Logger log = LoggerFactory.getLogger(UserEventHandler.class);

    private final RecipientRepository recipients;
    private final IdempotencyService idempotency;

    public UserEventHandler(RecipientRepository recipients, IdempotencyService idempotency) {
        this.recipients = recipients;
        this.idempotency = idempotency;
    }

    @Transactional
    public void handle(EventEnvelope event) {
        if (!idempotency.markProcessed(event.eventId(), CONSUMER)) {
            log.info("Événement {} déjà traité, ignoré", event.eventId());
            return;
        }
        if (!event.eventType().startsWith("User")) {
            return;
        }
        JsonNode d = event.data();
        if (!d.hasNonNull("userId") || !d.hasNonNull("email")) {
            throw new InvalidEventException("Événement utilisateur incomplet (userId, email)");
        }
        long userId = d.get("userId").asLong();
        String fullName = (d.path("firstName").asText("") + " " + d.path("lastName").asText("")).trim();
        boolean active = !"UserDeactivated".equals(event.eventType()) && d.path("active").asBoolean(true);

        Recipient existing = recipients.findById(userId).orElse(null);
        if (existing == null) {
            recipients.save(new Recipient(userId, d.get("email").asText(), fullName.isEmpty() ? d.get("email").asText() : fullName,
                    d.path("role").asText("EMPLOYEE"), active, event.occurredAt()));
        } else if (existing.getSourceEventAt().isAfter(event.occurredAt())) {
            log.info("Événement {} plus ancien que l'état connu de l'utilisateur {} : ignoré", event.eventId(), userId);
        } else {
            existing.update(d.get("email").asText(), fullName.isEmpty() ? d.get("email").asText() : fullName,
                    d.path("role").asText(existing.getRole()), active, event.occurredAt());
        }
    }
}
