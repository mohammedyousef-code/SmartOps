package com.smartops.auditservice.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartops.auditservice.domain.AuditEvent;

import java.time.Instant;

public record AuditEventResponse(Long id, String eventId, String eventType, String routingKey, String producer,
                                 Long actorId, String entityType, String entityId, String correlationId,
                                 JsonNode payload, Instant occurredAt, Instant recordedAt) {

    public static AuditEventResponse from(AuditEvent e, JsonNode payload) {
        return new AuditEventResponse(e.getId(), e.getEventId(), e.getEventType(), e.getRoutingKey(), e.getProducer(),
                e.getActorId(), e.getEntityType(), e.getEntityId(), e.getCorrelationId(), payload,
                e.getOccurredAt(), e.getRecordedAt());
    }
}
