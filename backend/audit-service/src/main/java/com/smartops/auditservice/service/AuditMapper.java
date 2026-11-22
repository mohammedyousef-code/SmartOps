package com.smartops.auditservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartops.auditservice.support.EventEnvelope;
import com.smartops.auditservice.support.InvalidEventException;

import java.util.Locale;

/**
 * Déduit d'un événement les champs d'audit (type et identifiant d'entité, auteur de l'action) et prépare la
 * charge utile à conserver. Les secrets sont masqués : le corps des emails (qui contient le lien de
 * réinitialisation de mot de passe) n'est JAMAIS conservé dans l'audit.
 */
public final class AuditMapper {

    private static final String[] ACTOR_FIELDS = {"actorId", "assignedBy", "resolvedBy", "authorId", "cancelledBy"};

    public record AuditFields(String entityType, String entityId, Long actorId, String payload) {
    }

    private AuditMapper() {
    }

    public static AuditFields map(EventEnvelope event, String routingKey, ObjectMapper mapper) {
        String prefix = routingKey == null || routingKey.isBlank() ? "unknown" : routingKey.split("\\.")[0];
        String entityType = switch (prefix) {
            case "ticket", "sla", "incident" -> "TICKET";
            default -> prefix.toUpperCase(Locale.ROOT);
        };
        JsonNode data = event.data();
        String entityId = switch (prefix) {
            case "ticket", "sla", "incident" -> text(data, "ticketId");
            case "intervention" -> text(data, "interventionId");
            case "user" -> text(data, "userId");
            default -> null;
        };
        return new AuditFields(entityType, entityId, actor(event), redactedPayload(event, mapper));
    }

    private static Long actor(EventEnvelope event) {
        JsonNode data = event.data();
        for (String field : ACTOR_FIELDS) {
            if (data.hasNonNull(field)) {
                return data.get(field).asLong();
            }
        }
        if ("TicketCreated".equals(event.eventType()) && data.hasNonNull("createdBy")) {
            return data.get("createdBy").asLong();
        }
        return null;
    }

    private static String redactedPayload(EventEnvelope event, ObjectMapper mapper) {
        if (!"NotificationRequested".equals(event.eventType())) {
            return event.raw();
        }
        try {
            JsonNode root = mapper.readTree(event.raw());
            if (root.path("data") instanceof ObjectNode data && data.has("body")) {
                data.put("body", "[REDACTED]");
            }
            return mapper.writeValueAsString(root);
        } catch (Exception e) {
            throw new InvalidEventException("Impossible de masquer la charge utile de l'événement", e);
        }
    }

    private static String text(JsonNode data, String field) {
        JsonNode value = data.get(field);
        return (value == null || value.isNull()) ? null : value.asText();
    }
}
