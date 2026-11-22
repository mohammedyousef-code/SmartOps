package com.smartops.ticketservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.ticketservice.domain.Comment;
import com.smartops.ticketservice.repository.CommentRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import com.smartops.ticketservice.support.EventEnvelope;
import com.smartops.ticketservice.support.InvalidEventException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InterventionEventHandlerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Mock
    IdempotencyService idempotency;
    @Mock
    TicketWorkflowService workflow;
    @Mock
    CommentRepository comments;
    @Mock
    TicketRepository tickets;

    InterventionEventHandler handler;

    @BeforeEach
    void setUp() {
        handler = new InterventionEventHandler(idempotency, workflow, comments, tickets);
    }

    private static EventEnvelope event(String type, String dataJson) {
        return EventEnvelope.parse(MAPPER, "{\"eventId\":\"11111111-1111-1111-1111-111111111111\",\"eventType\":\""
                + type + "\",\"version\":1,\"occurredAt\":\"2026-11-21T10:00:00Z\",\"correlationId\":\"corr-12345\","
                + "\"producer\":\"intervention-service\",\"data\":" + dataJson + "}");
    }

    @Test
    void startedEventMovesTheTicketToInProgress() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);

        handler.handle(event("InterventionStarted", "{\"ticketId\":42,\"technicianId\":20,\"interventionId\":7}"));

        verify(workflow).startFromIntervention(eq(42L), eq(20L), any(Instant.class));
    }

    @Test
    void duplicateEventIsIgnored() {
        when(idempotency.markProcessed(any(), any())).thenReturn(false);

        handler.handle(event("InterventionStarted", "{\"ticketId\":42,\"technicianId\":20}"));

        verifyNoInteractions(workflow, comments, tickets);
    }

    @Test
    void completedEventLeavesASystemCommentWithTheReport() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(tickets.existsById(42L)).thenReturn(true);

        handler.handle(event("InterventionCompleted", "{\"ticketId\":42,\"interventionId\":7,"
                + "\"technicianEmail\":\"tech@x.com\",\"durationMinutes\":35,\"resolutionReport\":\"Toner remplacé\"}"));

        ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
        verify(comments).save(saved.capture());
        assertThat(saved.getValue().getAuthorId()).isEqualTo(0L);
        assertThat(saved.getValue().getContent()).contains("Intervention n°7", "tech@x.com", "35 min", "Toner remplacé");
    }

    @Test
    void commentIsSkippedWhenTheTicketDoesNotExist() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(tickets.existsById(99L)).thenReturn(false);

        handler.handle(event("InterventionCancelled", "{\"ticketId\":99,\"interventionId\":7,\"reason\":\"erreur\"}"));

        verify(comments, never()).save(any(Comment.class));
    }

    @Test
    void unknownEventTypesAreIgnored() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);

        handler.handle(event("SomethingElse", "{}"));

        verifyNoInteractions(workflow, comments);
    }

    @Test
    void poisonMessagesAreRejectedByTheParser() {
        assertThatThrownBy(() -> EventEnvelope.parse(MAPPER, "ceci n'est pas du JSON"))
                .isInstanceOf(InvalidEventException.class);
        assertThatThrownBy(() -> EventEnvelope.parse(MAPPER, "{\"eventType\":\"X\",\"data\":{}}"))
                .isInstanceOf(InvalidEventException.class);
    }
}
