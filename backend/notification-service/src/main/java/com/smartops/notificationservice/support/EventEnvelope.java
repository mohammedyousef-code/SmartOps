package com.smartops.notificationservice.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;

/** Enveloppe commune des événements : eventId, eventType, version, occurredAt, correlationId, producer, data. */
public record EventEnvelope(String eventId, String eventType, Instant occurredAt, String correlationId,
                            String producer, JsonNode data, String raw) {

    public static EventEnvelope parse(ObjectMapper mapper, String body) {
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (JsonProcessingException e) {
            throw new InvalidEventException("JSON invalide", e);
        }
        if (root == null || !root.isObject()) {
            throw new InvalidEventException("Enveloppe d'événement invalide");
        }
        String eventId = text(root, "eventId");
        String eventType = text(root, "eventType");
        if (eventId == null || eventType == null || !root.has("data")) {
            throw new InvalidEventException("Enveloppe incomplète (eventId, eventType et data sont obligatoires)");
        }
        return new EventEnvelope(eventId, eventType, instant(root.get("occurredAt")), text(root, "correlationId"),
                text(root, "producer"), root.get("data"), body);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return (value == null || value.isNull() || value.asText().isBlank()) ? null : value.asText();
    }

    private static Instant instant(JsonNode value) {
        if (value == null || value.isNull()) {
            return Instant.now();
        }
        try {
            return Instant.parse(value.asText());
        } catch (RuntimeException e) {
            return Instant.now();
        }
    }
}
