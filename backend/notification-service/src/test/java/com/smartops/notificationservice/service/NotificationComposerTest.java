package com.smartops.notificationservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.notificationservice.service.NotificationComposer.Composed;
import com.smartops.notificationservice.service.NotificationComposer.Target;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationComposerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode json(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static final String BASE = "\"ticketId\":42,\"reference\":\"TCK-2026-000042\",\"title\":\"Wi-Fi HS\","
            + "\"category\":\"NETWORK\",\"priority\":\"HIGH\",\"createdBy\":10,\"createdByEmail\":\"emp@x.com\"";

    @Test
    void ticketCreatedNotifiesTheCreatorAndAllAdmins() {
        Composed c = NotificationComposer.compose("TicketCreated", json("{" + BASE + "}")).orElseThrow();

        assertThat(c.title()).isEqualTo("Nouveau ticket TCK-2026-000042");
        assertThat(c.body()).contains("Wi-Fi HS", "NETWORK", "HIGH");
        assertThat(c.targets()).contains(new Target(10L, "emp@x.com", null), new Target(null, null, "ADMIN"));
        assertThat(c.ticketId()).isEqualTo(42L);
    }

    @Test
    void ticketAssignedNotifiesTheTechnicianAndTheCreator() {
        Composed c = NotificationComposer.compose("TicketAssigned", json("{" + BASE
                + ",\"technicianId\":20,\"technicianEmail\":\"tech@x.com\",\"assignedBy\":1}")).orElseThrow();

        assertThat(c.targets()).contains(new Target(20L, "tech@x.com", null), new Target(10L, "emp@x.com", null));
        assertThat(c.actorId()).isEqualTo(1L);
    }

    @Test
    void statusChangeBuildsAReadableFrenchMessage() {
        Composed c = NotificationComposer.compose("TicketUpdated", json("{" + BASE + ",\"assignedTo\":20,"
                + "\"changes\":{\"status\":{\"from\":\"ASSIGNED\",\"to\":\"IN_PROGRESS\"}},\"reason\":\"Prise en charge\",\"actorId\":20}"))
                .orElseThrow();

        assertThat(c.title()).isEqualTo("Ticket TCK-2026-000042 : en cours");
        assertThat(c.body()).contains("Statut : assigné → en cours", "Motif : Prise en charge");
        assertThat(c.actorId()).isEqualTo(20L);
    }

    @Test
    void priorityChangeIsDescribed() {
        Composed c = NotificationComposer.compose("TicketUpdated", json("{" + BASE + ",\"assignedTo\":20,"
                + "\"changes\":{\"priority\":{\"from\":\"LOW\",\"to\":\"CRITICAL\"}},\"actorId\":1}")).orElseThrow();

        assertThat(c.title()).isEqualTo("Ticket TCK-2026-000042 mis à jour");
        assertThat(c.body()).contains("Priorité : LOW → CRITICAL");
    }

    @Test
    void updatesToAssignedOrResolvedAreSkippedBecauseDedicatedEventsExist() {
        assertThat(NotificationComposer.compose("TicketUpdated", json("{" + BASE
                + ",\"changes\":{\"status\":{\"from\":\"OPEN\",\"to\":\"ASSIGNED\"}}}"))).isEmpty();
        assertThat(NotificationComposer.compose("TicketUpdated", json("{" + BASE
                + ",\"changes\":{\"status\":{\"from\":\"IN_PROGRESS\",\"to\":\"RESOLVED\"}}}"))).isEmpty();
    }

    @Test
    void resolvedTicketAsksTheCreatorToConfirm() {
        Composed c = NotificationComposer.compose("TicketResolved", json("{" + BASE
                + ",\"resolutionDetails\":\"Borne remplacée\",\"resolvedBy\":20}")).orElseThrow();

        assertThat(c.body()).contains("Borne remplacée", "confirmer");
        assertThat(c.targets()).containsExactly(new Target(10L, "emp@x.com", null));
    }

    @Test
    void commentExcludesItsAuthorViaActorId() {
        Composed c = NotificationComposer.compose("CommentAdded", json("{" + BASE
                + ",\"assignedTo\":20,\"authorId\":10,\"authorEmail\":\"emp@x.com\"}")).orElseThrow();

        assertThat(c.actorId()).isEqualTo(10L);
        assertThat(c.targets()).hasSize(2);
    }

    @Test
    void slaWarningTargetsAssigneeAndAdmins() {
        Composed c = NotificationComposer.compose("SlaDeadlineApproaching", json("{" + BASE
                + ",\"assignedTo\":20,\"slaResolutionDue\":\"2026-11-21T12:00:00Z\"}")).orElseThrow();

        assertThat(c.targets()).contains(new Target(20L, null, null), new Target(null, null, "ADMIN"));
    }

    @Test
    void escalationAlsoReachesManagers() {
        Composed c = NotificationComposer.compose("IncidentEscalated", json("{" + BASE
                + ",\"assignedTo\":20,\"reason\":\"RESOLUTION_BREACHED\"}")).orElseThrow();

        assertThat(c.title()).isEqualTo("SLA dépassé : TCK-2026-000042");
        assertThat(c.body()).contains("délai de résolution");
        assertThat(c.targets()).contains(new Target(null, null, "ADMIN"), new Target(null, null, "MANAGER"));
    }

    @Test
    void unknownEventsProduceNothing() {
        assertThat(NotificationComposer.compose("TicketAnalyzed", json("{}"))).isEqualTo(Optional.empty());
        assertThat(NotificationComposer.compose("InterventionStarted", json("{}"))).isEmpty();
    }
}
