package com.smartops.ticketservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.ticketservice.domain.AiSuggestion;
import com.smartops.ticketservice.domain.AiSuggestionStatus;
import com.smartops.ticketservice.domain.Category;
import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.repository.AiSuggestionRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import com.smartops.ticketservice.support.EventEnvelope;
import com.smartops.ticketservice.support.InvalidEventException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiResultsHandlerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Mock
    IdempotencyService idempotency;
    @Mock
    TicketRepository tickets;
    @Mock
    AiSuggestionRepository suggestions;

    AiResultsHandler handler;

    @BeforeEach
    void setUp() {
        handler = new AiResultsHandler(idempotency, tickets, suggestions);
    }

    private static EventEnvelope event(String type, String dataJson) {
        return EventEnvelope.parse(MAPPER, "{\"eventId\":\"99999999-0000-0000-0000-000000000001\",\"eventType\":\"" + type
                + "\",\"version\":1,\"occurredAt\":\"2026-11-23T10:00:00Z\",\"correlationId\":\"corr-12345\","
                + "\"producer\":\"ai-service\",\"data\":" + dataJson + "}");
    }

    private Ticket ticket(TicketStatus status) {
        Ticket t = new Ticket("Wi-Fi HS", "desc", new Category("OTHER", "Autres", null), 1L, Priority.MEDIUM, 10L, "emp@x.com");
        t.setStatus(status);
        return t;
    }

    private static final String ANALYSIS = "{\"ticketId\":42,\"category\":\"NETWORK\",\"priority\":\"HIGH\",\"summary\":\"Perte du Wi-Fi\","
            + "\"similarTicketIds\":[7,9],\"source\":\"LLM\"}";

    @Test
    void storesAPendingSuggestionForAnOpenTicket() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(tickets.findById(42L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN)));
        when(suggestions.findByTicketIdAndStatus(42L, AiSuggestionStatus.PENDING)).thenReturn(List.of());

        handler.handle(event("TicketAnalyzed", ANALYSIS));

        ArgumentCaptor<AiSuggestion> saved = ArgumentCaptor.forClass(AiSuggestion.class);
        verify(suggestions).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(AiSuggestionStatus.PENDING);
        assertThat(saved.getValue().getCategoryCode()).isEqualTo("NETWORK");
        assertThat(saved.getValue().getPriority()).isEqualTo("HIGH");
        assertThat(saved.getValue().getSimilarTicketIds()).isEqualTo("[7,9]");
        assertThat(saved.getValue().getSource()).isEqualTo("LLM");
    }

    @Test
    void ignoresASuggestionForATicketThatAlreadyMovedOn() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(tickets.findById(42L)).thenReturn(Optional.of(ticket(TicketStatus.IN_PROGRESS)));
        when(suggestions.findByTicketIdAndStatus(42L, AiSuggestionStatus.PENDING)).thenReturn(List.of());

        handler.handle(event("TicketAnalyzed", ANALYSIS));

        ArgumentCaptor<AiSuggestion> saved = ArgumentCaptor.forClass(AiSuggestion.class);
        verify(suggestions).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(AiSuggestionStatus.IGNORED);
    }

    @Test
    void aNewAnalysisSupersedesThePendingOne() {
        AiSuggestion old = new AiSuggestion(42L, "OTHER", "LOW", null, "[]", "FALLBACK", AiSuggestionStatus.PENDING, java.time.Instant.now());
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(tickets.findById(42L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN)));
        when(suggestions.findByTicketIdAndStatus(42L, AiSuggestionStatus.PENDING)).thenReturn(List.of(old));

        handler.handle(event("TicketAnalyzed", ANALYSIS));

        assertThat(old.getStatus()).isEqualTo(AiSuggestionStatus.IGNORED);
    }

    @Test
    void anUnknownPriorityIsDroppedRatherThanStored() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(tickets.findById(42L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN)));
        when(suggestions.findByTicketIdAndStatus(42L, AiSuggestionStatus.PENDING)).thenReturn(List.of());

        handler.handle(event("TicketAnalyzed", "{\"ticketId\":42,\"category\":\"NETWORK\",\"priority\":\"URGENTISSIME\"}"));

        ArgumentCaptor<AiSuggestion> saved = ArgumentCaptor.forClass(AiSuggestion.class);
        verify(suggestions).save(saved.capture());
        assertThat(saved.getValue().getPriority()).isNull();
        assertThat(saved.getValue().getSource()).isEqualTo("LLM");
    }

    @Test
    void duplicateEventsAndForeignEventTypesAreIgnored() {
        when(idempotency.markProcessed(any(), any())).thenReturn(false);
        handler.handle(event("TicketAnalyzed", ANALYSIS));
        verifyNoInteractions(tickets, suggestions);

        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        handler.handle(event("TicketCreated", "{}"));
        verifyNoInteractions(tickets, suggestions);
    }

    @Test
    void unknownTicketIsSkippedAndBrokenEventsGoToTheDlq() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(tickets.findById(42L)).thenReturn(Optional.empty());
        handler.handle(event("TicketAnalyzed", ANALYSIS));
        verify(suggestions, never()).save(any(AiSuggestion.class));

        assertThatThrownBy(() -> handler.handle(event("TicketAnalyzed", "{\"category\":\"NETWORK\"}")))
                .isInstanceOf(InvalidEventException.class);
    }
}
