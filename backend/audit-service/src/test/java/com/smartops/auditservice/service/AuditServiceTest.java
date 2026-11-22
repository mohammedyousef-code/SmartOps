package com.smartops.auditservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.auditservice.domain.AuditEvent;
import com.smartops.auditservice.repository.AuditEventRepository;
import com.smartops.auditservice.support.EventEnvelope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Mock
    AuditEventRepository repository;

    AuditService service;

    @BeforeEach
    void setUp() {
        service = new AuditService(repository, MAPPER);
    }

    private static EventEnvelope event() {
        return EventEnvelope.parse(MAPPER, "{\"eventId\":\"eeeeeeee-0000-0000-0000-000000000001\",\"eventType\":\"TicketCreated\","
                + "\"version\":1,\"occurredAt\":\"2026-11-21T10:00:00Z\",\"correlationId\":\"corr-12345\","
                + "\"producer\":\"ticket-service\",\"data\":{\"ticketId\":42,\"createdBy\":10}}");
    }

    @Test
    void newEventIsRecordedWithAllAuditFields() {
        when(repository.existsByEventId("eeeeeeee-0000-0000-0000-000000000001")).thenReturn(false);

        boolean recorded = service.record(event(), "ticket.created");

        assertThat(recorded).isTrue();
        ArgumentCaptor<AuditEvent> saved = ArgumentCaptor.forClass(AuditEvent.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getEventType()).isEqualTo("TicketCreated");
        assertThat(saved.getValue().getEntityType()).isEqualTo("TICKET");
        assertThat(saved.getValue().getEntityId()).isEqualTo("42");
        assertThat(saved.getValue().getActorId()).isEqualTo(10L);
        assertThat(saved.getValue().getCorrelationId()).isEqualTo("corr-12345");
        assertThat(saved.getValue().getRoutingKey()).isEqualTo("ticket.created");
    }

    @Test
    void duplicateDeliveryIsIgnoredSoTheJournalHasOneEntryPerEvent() {
        when(repository.existsByEventId("eeeeeeee-0000-0000-0000-000000000001")).thenReturn(true);

        boolean recorded = service.record(event(), "ticket.created");

        assertThat(recorded).isFalse();
        verify(repository, never()).save(any(AuditEvent.class));
    }
}
