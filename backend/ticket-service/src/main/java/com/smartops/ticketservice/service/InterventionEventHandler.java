package com.smartops.ticketservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartops.ticketservice.domain.Comment;
import com.smartops.ticketservice.repository.CommentRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import com.smartops.ticketservice.support.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Réagit aux événements de l'intervention-service (cohérence à terme entre les deux services) :
 * le démarrage d'une intervention fait passer le ticket en IN_PROGRESS ; la fin ou l'annulation laisse une
 * trace dans la conversation du ticket.
 */
@Service
public class InterventionEventHandler {

    static final String CONSUMER = "ticket-service.intervention-events";
    static final Long SYSTEM_AUTHOR_ID = 0L;
    static final String SYSTEM_AUTHOR_EMAIL = "system@smartops";

    private static final Logger log = LoggerFactory.getLogger(InterventionEventHandler.class);
    private static final int REPORT_EXCERPT = 500;

    private final IdempotencyService idempotency;
    private final TicketWorkflowService workflow;
    private final CommentRepository comments;
    private final TicketRepository tickets;

    public InterventionEventHandler(IdempotencyService idempotency, TicketWorkflowService workflow,
                                    CommentRepository comments, TicketRepository tickets) {
        this.idempotency = idempotency;
        this.workflow = workflow;
        this.comments = comments;
        this.tickets = tickets;
    }

    @Transactional
    public void handle(EventEnvelope event) {
        if (!idempotency.markProcessed(event.eventId(), CONSUMER)) {
            log.info("Événement {} déjà traité, ignoré", event.eventId());
            return;
        }
        switch (event.eventType()) {
            case "InterventionStarted" -> onStarted(event.data());
            case "InterventionCompleted" -> onCompleted(event.data());
            case "InterventionCancelled" -> onCancelled(event.data());
            default -> log.debug("Type d'événement ignoré : {}", event.eventType());
        }
    }

    private void onStarted(JsonNode data) {
        long ticketId = data.path("ticketId").asLong();
        long technicianId = data.path("technicianId").asLong();
        boolean moved = workflow.startFromIntervention(ticketId, technicianId, Instant.now());
        log.info("Intervention démarrée sur le ticket {} : passage en IN_PROGRESS {}", ticketId,
                moved ? "effectué" : "non nécessaire");
    }

    private void onCompleted(JsonNode data) {
        StringBuilder content = new StringBuilder("Intervention n°" + data.path("interventionId").asLong()
                + " terminée par " + data.path("technicianEmail").asText("?") + ".");
        if (data.hasNonNull("durationMinutes")) {
            content.append(" Durée : ").append(data.path("durationMinutes").asLong()).append(" min.");
        }
        String report = data.path("resolutionReport").asText("");
        if (!report.isBlank()) {
            content.append("\nRapport : ").append(report.length() > REPORT_EXCERPT
                    ? report.substring(0, REPORT_EXCERPT) + "…" : report);
        }
        addSystemComment(data.path("ticketId").asLong(), content.toString());
    }

    private void onCancelled(JsonNode data) {
        addSystemComment(data.path("ticketId").asLong(), "Intervention n°" + data.path("interventionId").asLong()
                + " annulée : " + data.path("reason").asText("sans motif"));
    }

    /** Commentaire « système » : pas de nouvel événement (évite toute boucle entre services). */
    private void addSystemComment(long ticketId, String content) {
        if (!tickets.existsById(ticketId)) {
            log.warn("Ticket {} introuvable : commentaire système ignoré", ticketId);
            return;
        }
        comments.save(new Comment(ticketId, SYSTEM_AUTHOR_ID, SYSTEM_AUTHOR_EMAIL, content, Instant.now()));
    }
}
