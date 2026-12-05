package com.smartops.ticketservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartops.ticketservice.domain.AiSuggestion;
import com.smartops.ticketservice.domain.AiSuggestionStatus;
import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.repository.AiSuggestionRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import com.smartops.ticketservice.support.EventEnvelope;
import com.smartops.ticketservice.support.InvalidEventException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Reçoit le résultat de l'analyse IA (TicketAnalyzed, asynchrone : cohérence à terme). La suggestion est ENREGISTRÉE,
 * jamais appliquée : si le ticket a déjà avancé (en cours, résolu...), elle est marquée IGNORED.
 */
@Service
public class AiResultsHandler {

    static final String CONSUMER = "ticket-service.ai-results";
    private static final Set<TicketStatus> SUGGESTIBLE = EnumSet.of(TicketStatus.OPEN, TicketStatus.ASSIGNED, TicketStatus.REOPENED);
    private static final Logger log = LoggerFactory.getLogger(AiResultsHandler.class);

    private final IdempotencyService idempotency;
    private final TicketRepository tickets;
    private final AiSuggestionRepository suggestions;

    public AiResultsHandler(IdempotencyService idempotency, TicketRepository tickets, AiSuggestionRepository suggestions) {
        this.idempotency = idempotency;
        this.tickets = tickets;
        this.suggestions = suggestions;
    }

    @Transactional
    public void handle(EventEnvelope event) {
        if (!idempotency.markProcessed(event.eventId(), CONSUMER)) {
            log.info("Événement {} déjà traité, ignoré", event.eventId());
            return;
        }
        if (!"TicketAnalyzed".equals(event.eventType())) {
            return;
        }
        JsonNode data = event.data();
        long ticketId = data.path("ticketId").asLong(0);
        if (ticketId <= 0) {
            throw new InvalidEventException("TicketAnalyzed sans ticketId exploitable");
        }
        Optional<Ticket> ticket = tickets.findById(ticketId);
        if (ticket.isEmpty()) {
            log.warn("Ticket {} introuvable : suggestion IA ignorée", ticketId);
            return;
        }
        // Une nouvelle analyse remplace les suggestions en attente
        suggestions.findByTicketIdAndStatus(ticketId, AiSuggestionStatus.PENDING)
                .forEach(old -> old.setStatus(AiSuggestionStatus.IGNORED));

        AiSuggestionStatus status = SUGGESTIBLE.contains(ticket.get().getStatus())
                ? AiSuggestionStatus.PENDING : AiSuggestionStatus.IGNORED;
        suggestions.save(new AiSuggestion(ticketId, text(data, "category"), validPriority(text(data, "priority")),
                text(data, "summary"), data.has("similarTicketIds") ? data.get("similarTicketIds").toString() : "[]",
                text(data, "source") == null ? "LLM" : text(data, "source"), status, Instant.now()));
    }

    private static String text(JsonNode data, String field) {
        JsonNode value = data.get(field);
        return (value == null || value.isNull() || value.asText().isBlank()) ? null : value.asText();
    }

    /** La priorité suggérée n'est conservée que si elle fait partie des valeurs connues. */
    private static String validPriority(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Priority.valueOf(value.trim().toUpperCase()).name();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
