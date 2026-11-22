package com.smartops.notificationservice.service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Décide, pour chaque type d'événement, QUI est notifié et avec QUEL texte (logique pure, sans base de données).
 * Les événements TicketUpdated vers ASSIGNED ou RESOLVED sont ignorés : TicketAssigned et TicketResolved
 * portent déjà la notification (évite les doublons).
 */
public final class NotificationComposer {

    /** Destinataire visé : un utilisateur précis (avec email de secours tiré de l'événement) ou tout un rôle. */
    public record Target(Long userId, String fallbackEmail, String role) {
        static Target user(Long userId, String fallbackEmail) {
            return new Target(userId, fallbackEmail, null);
        }

        static Target role(String role) {
            return new Target(null, null, role);
        }
    }

    public record Composed(String type, String title, String body, Long ticketId, Long actorId, List<Target> targets) {
    }

    private static final Map<String, String> STATUS_LABELS = Map.of(
            "OPEN", "ouvert", "ASSIGNED", "assigné", "IN_PROGRESS", "en cours", "PENDING", "en attente",
            "RESOLVED", "résolu", "CLOSED", "clos", "REOPENED", "rouvert");

    private NotificationComposer() {
    }

    public static Optional<Composed> compose(String eventType, JsonNode d) {
        return switch (eventType) {
            case "TicketCreated" -> Optional.of(ticketCreated(d));
            case "TicketAssigned" -> Optional.of(ticketAssigned(d));
            case "TicketUpdated" -> ticketUpdated(d);
            case "TicketResolved" -> Optional.of(ticketResolved(d));
            case "CommentAdded" -> Optional.of(commentAdded(d));
            case "SlaDeadlineApproaching" -> Optional.of(slaWarning(d));
            case "IncidentEscalated" -> Optional.of(incidentEscalated(d));
            case "InterventionCompleted" -> Optional.of(interventionCompleted(d));
            case "InterventionCancelled" -> Optional.of(interventionCancelled(d));
            default -> Optional.empty();
        };
    }

    private static Composed ticketCreated(JsonNode d) {
        String body = "Le ticket " + ref(d) + " « " + title(d) + " » a été créé (catégorie " + d.path("category").asText("?")
                + ", priorité " + d.path("priority").asText("?") + ").";
        return new Composed("TICKET_CREATED", "Nouveau ticket " + ref(d), body, ticketId(d), null,
                List.of(creator(d), Target.role("ADMIN")));
    }

    private static Composed ticketAssigned(JsonNode d) {
        String body = "Le ticket " + ref(d) + " « " + title(d) + " » (priorité " + d.path("priority").asText("?")
                + ") est assigné à " + d.path("technicianEmail").asText("un technicien") + ".";
        return new Composed("TICKET_ASSIGNED", "Ticket " + ref(d) + " assigné", body, ticketId(d),
                longOrNull(d, "assignedBy"),
                List.of(Target.user(longOrNull(d, "technicianId"), text(d, "technicianEmail")), creator(d)));
    }

    private static Optional<Composed> ticketUpdated(JsonNode d) {
        JsonNode changes = d.path("changes");
        String newStatus = changes.path("status").path("to").asText(null);
        if ("ASSIGNED".equals(newStatus) || "RESOLVED".equals(newStatus)) {
            return Optional.empty();
        }
        List<String> lines = new ArrayList<>();
        Iterator<String> fields = changes.fieldNames();
        while (fields.hasNext()) {
            String field = fields.next();
            JsonNode change = changes.get(field);
            lines.add(switch (field) {
                case "status" -> "Statut : " + label(change.path("from").asText("?")) + " → " + label(change.path("to").asText("?"));
                case "priority" -> "Priorité : " + change.path("from").asText("?") + " → " + change.path("to").asText("?");
                case "category" -> "Catégorie : " + change.path("from").asText("?") + " → " + change.path("to").asText("?");
                case "departmentId" -> "Département modifié";
                case "estimatedResolutionMinutes" -> "Durée estimée : " + change.path("to").asText("?") + " min";
                default -> "Modification : " + field;
            });
        }
        if (lines.isEmpty()) {
            return Optional.empty();
        }
        StringBuilder body = new StringBuilder("Ticket " + ref(d) + " « " + title(d) + " »\n");
        lines.forEach(line -> body.append("- ").append(line).append('\n'));
        String reason = d.path("reason").asText("");
        if (newStatus != null && !reason.isBlank()) {
            body.append("Motif : ").append(reason);
        }
        String title = newStatus != null ? "Ticket " + ref(d) + " : " + label(newStatus) : "Ticket " + ref(d) + " mis à jour";
        return Optional.of(new Composed("TICKET_UPDATED", title, body.toString().trim(), ticketId(d),
                longOrNull(d, "actorId"),
                List.of(creator(d), Target.user(longOrNull(d, "assignedTo"), null))));
    }

    private static Composed ticketResolved(JsonNode d) {
        String body = "Le ticket " + ref(d) + " « " + title(d) + " » a été résolu.\nRésolution : "
                + d.path("resolutionDetails").asText("—")
                + "\nMerci de confirmer la résolution ou de rouvrir le ticket si le problème persiste.";
        return new Composed("TICKET_RESOLVED", "Ticket " + ref(d) + " résolu", body, ticketId(d),
                longOrNull(d, "resolvedBy"), List.of(creator(d)));
    }

    private static Composed commentAdded(JsonNode d) {
        String body = d.path("authorEmail").asText("Quelqu'un") + " a commenté le ticket " + ref(d) + " « " + title(d) + " ».";
        return new Composed("COMMENT_ADDED", "Nouveau commentaire sur " + ref(d), body, ticketId(d),
                longOrNull(d, "authorId"), List.of(creator(d), Target.user(longOrNull(d, "assignedTo"), null)));
    }

    private static Composed slaWarning(JsonNode d) {
        String body = "Le délai de résolution du ticket " + ref(d) + " « " + title(d) + " » (priorité "
                + d.path("priority").asText("?") + ") approche de son échéance : " + d.path("slaResolutionDue").asText("?") + ".";
        return new Composed("SLA_WARNING", "Échéance SLA proche : " + ref(d), body, ticketId(d), null,
                List.of(Target.user(longOrNull(d, "assignedTo"), null), Target.role("ADMIN")));
    }

    private static Composed incidentEscalated(JsonNode d) {
        String reason = "RESPONSE_BREACHED".equals(d.path("reason").asText()) ? "délai de réponse" : "délai de résolution";
        String body = "Le " + reason + " du ticket " + ref(d) + " « " + title(d) + " » (priorité "
                + d.path("priority").asText("?") + ") est dépassé. Action immédiate requise.";
        return new Composed("INCIDENT_ESCALATED", "SLA dépassé : " + ref(d), body, ticketId(d), null,
                List.of(Target.user(longOrNull(d, "assignedTo"), null), Target.role("ADMIN"), Target.role("MANAGER")));
    }

    private static Composed interventionCompleted(JsonNode d) {
        String body = "Intervention n°" + d.path("interventionId").asText("?") + " terminée sur le ticket "
                + d.path("ticketReference").asText("#" + d.path("ticketId").asText("?")) + " par "
                + d.path("technicianEmail").asText("?") + ".";
        return new Composed("INTERVENTION_COMPLETED", "Intervention terminée", body, longOrNull(d, "ticketId"), null,
                List.of(Target.role("ADMIN")));
    }

    private static Composed interventionCancelled(JsonNode d) {
        String body = "Intervention n°" + d.path("interventionId").asText("?") + " annulée sur le ticket "
                + d.path("ticketReference").asText("#" + d.path("ticketId").asText("?")) + " : "
                + d.path("reason").asText("sans motif") + ".";
        return new Composed("INTERVENTION_CANCELLED", "Intervention annulée", body, longOrNull(d, "ticketId"),
                longOrNull(d, "cancelledBy"), List.of(Target.role("ADMIN")));
    }

    // ---- utilitaires ----

    private static Target creator(JsonNode d) {
        return Target.user(longOrNull(d, "createdBy"), text(d, "createdByEmail"));
    }

    private static String ref(JsonNode d) {
        return d.path("reference").asText("#" + d.path("ticketId").asText("?"));
    }

    private static String title(JsonNode d) {
        return d.path("title").asText("sans titre");
    }

    private static Long ticketId(JsonNode d) {
        return longOrNull(d, "ticketId");
    }

    private static String label(String status) {
        return STATUS_LABELS.getOrDefault(status, status);
    }

    private static Long longOrNull(JsonNode d, String field) {
        JsonNode value = d.get(field);
        return (value == null || value.isNull()) ? null : value.asLong();
    }

    private static String text(JsonNode d, String field) {
        JsonNode value = d.get(field);
        return (value == null || value.isNull() || value.asText().isBlank()) ? null : value.asText();
    }
}
