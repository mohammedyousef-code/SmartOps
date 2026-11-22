package com.smartops.auditservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.auditservice.support.EventEnvelope;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuditMapperTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static EventEnvelope event(String type, String dataJson) {
        return EventEnvelope.parse(MAPPER, "{\"eventId\":\"dddddddd-0000-0000-0000-000000000001\",\"eventType\":\"" + type
                + "\",\"version\":1,\"occurredAt\":\"2026-11-21T10:00:00Z\",\"correlationId\":\"corr-12345\","
                + "\"producer\":\"p\",\"data\":" + dataJson + "}");
    }

    @Test
    void ticketEventsAreFiledUnderTheTicketWithTheActor() {
        AuditMapper.AuditFields f = AuditMapper.map(
                event("TicketAssigned", "{\"ticketId\":42,\"assignedBy\":1,\"technicianId\":20}"), "ticket.assigned", MAPPER);

        assertThat(f.entityType()).isEqualTo("TICKET");
        assertThat(f.entityId()).isEqualTo("42");
        assertThat(f.actorId()).isEqualTo(1L);
    }

    @Test
    void ticketCreationUsesTheCreatorAsActor() {
        AuditMapper.AuditFields f = AuditMapper.map(
                event("TicketCreated", "{\"ticketId\":42,\"createdBy\":10}"), "ticket.created", MAPPER);

        assertThat(f.actorId()).isEqualTo(10L);
    }

    @Test
    void slaAndIncidentEventsConcernTheTicket() {
        assertThat(AuditMapper.map(event("SlaDeadlineApproaching", "{\"ticketId\":7}"), "sla.warning", MAPPER).entityType())
                .isEqualTo("TICKET");
        assertThat(AuditMapper.map(event("IncidentEscalated", "{\"ticketId\":7}"), "incident.escalated", MAPPER).entityId())
                .isEqualTo("7");
    }

    @Test
    void interventionAndUserEventsUseTheirOwnIdentifiers() {
        AuditMapper.AuditFields intervention = AuditMapper.map(
                event("InterventionCompleted", "{\"interventionId\":9,\"ticketId\":42}"), "intervention.completed", MAPPER);
        AuditMapper.AuditFields user = AuditMapper.map(
                event("UserCreated", "{\"userId\":5,\"email\":\"a@b.c\"}"), "user.created", MAPPER);

        assertThat(intervention.entityType()).isEqualTo("INTERVENTION");
        assertThat(intervention.entityId()).isEqualTo("9");
        assertThat(user.entityType()).isEqualTo("USER");
        assertThat(user.entityId()).isEqualTo("5");
        assertThat(user.actorId()).isNull();
    }

    @Test
    void emailBodiesAreRedactedBecauseTheyContainResetLinks() throws Exception {
        EventEnvelope e = event("NotificationRequested", "{\"type\":\"PASSWORD_RESET\",\"recipientEmail\":\"sara@x.com\","
                + "\"subject\":\"Reset\",\"body\":\"https://app/reset?token=SECRET123\"}");

        AuditMapper.AuditFields f = AuditMapper.map(e, "notification.requested", MAPPER);

        assertThat(f.payload()).doesNotContain("SECRET123").contains("[REDACTED]");
        JsonNode stored = MAPPER.readTree(f.payload());
        assertThat(stored.path("data").path("subject").asText()).isEqualTo("Reset");
        assertThat(f.entityType()).isEqualTo("NOTIFICATION");
    }

    @Test
    void otherPayloadsAreStoredUntouched() {
        EventEnvelope e = event("TicketCreated", "{\"ticketId\":1,\"createdBy\":2}");

        assertThat(AuditMapper.map(e, "ticket.created", MAPPER).payload()).isEqualTo(e.raw());
    }

    @Test
    void missingRoutingKeyDoesNotBreakTheMapping() {
        AuditMapper.AuditFields f = AuditMapper.map(event("Mystery", "{}"), null, MAPPER);

        assertThat(f.entityType()).isEqualTo("UNKNOWN");
        assertThat(f.entityId()).isNull();
    }
}
