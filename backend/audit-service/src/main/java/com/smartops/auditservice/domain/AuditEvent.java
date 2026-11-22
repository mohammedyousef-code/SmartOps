package com.smartops.auditservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Entrée d'audit immuable : aucun setter, aucune colonne modifiable. */
@Entity
@Table(name = "audit_events")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, updatable = false, length = 36)
    private String eventId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 100)
    private String eventType;

    @Column(name = "routing_key", updatable = false, length = 100)
    private String routingKey;

    @Column(updatable = false, length = 100)
    private String producer;

    @Column(name = "actor_id", updatable = false)
    private Long actorId;

    @Column(name = "entity_type", nullable = false, updatable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id", updatable = false, length = 64)
    private String entityId;

    @Column(name = "correlation_id", updatable = false, length = 64)
    private String correlationId;

    @Column(nullable = false, updatable = false)
    private String payload;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    protected AuditEvent() {
    }

    public AuditEvent(String eventId, String eventType, String routingKey, String producer, Long actorId,
                      String entityType, String entityId, String correlationId, String payload,
                      Instant occurredAt, Instant recordedAt) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.routingKey = routingKey;
        this.producer = producer;
        this.actorId = actorId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.correlationId = correlationId;
        this.payload = payload;
        this.occurredAt = occurredAt;
        this.recordedAt = recordedAt;
    }

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public String getRoutingKey() { return routingKey; }
    public String getProducer() { return producer; }
    public Long getActorId() { return actorId; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public String getCorrelationId() { return correlationId; }
    public String getPayload() { return payload; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getRecordedAt() { return recordedAt; }
}
