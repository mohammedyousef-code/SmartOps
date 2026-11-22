package com.smartops.auditservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.auditservice.domain.AuditEvent;
import com.smartops.auditservice.dto.AuditEventResponse;
import com.smartops.auditservice.dto.PageResponse;
import com.smartops.auditservice.exception.NotFoundException;
import com.smartops.auditservice.repository.AuditEventRepository;
import com.smartops.auditservice.support.EventEnvelope;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository repository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    /** Idempotent : l'identifiant d'événement est unique, un doublon est simplement ignoré. */
    @Transactional
    public boolean record(EventEnvelope event, String routingKey) {
        if (repository.existsByEventId(event.eventId())) {
            log.info("Événement {} déjà audité, ignoré", event.eventId());
            return false;
        }
        AuditMapper.AuditFields fields = AuditMapper.map(event, routingKey, objectMapper);
        repository.save(new AuditEvent(event.eventId(), event.eventType(), routingKey, event.producer(),
                fields.actorId(), fields.entityType(), fields.entityId(), event.correlationId(),
                fields.payload(), event.occurredAt(), Instant.now()));
        return true;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEventResponse> search(String eventType, String entityType, String entityId, Long actorId,
                                                   Instant from, Instant to, Pageable pageable) {
        Specification<AuditEvent> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (eventType != null && !eventType.isBlank()) {
                predicates.add(cb.equal(root.get("eventType"), eventType));
            }
            if (entityType != null && !entityType.isBlank()) {
                predicates.add(cb.equal(root.get("entityType"), entityType.toUpperCase()));
            }
            if (entityId != null && !entityId.isBlank()) {
                predicates.add(cb.equal(root.get("entityId"), entityId));
            }
            if (actorId != null) {
                predicates.add(cb.equal(root.get("actorId"), actorId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("occurredAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<Instant>get("occurredAt"), to));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<AuditEvent> page = repository.findAll(spec, pageable);
        return PageResponse.from(page.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public AuditEventResponse get(Long id) {
        return toResponse(repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Entrée d'audit introuvable : " + id)));
    }

    private AuditEventResponse toResponse(AuditEvent event) {
        JsonNode payload;
        try {
            payload = objectMapper.readTree(event.getPayload());
        } catch (Exception e) {
            payload = objectMapper.valueToTree(event.getPayload());
        }
        return AuditEventResponse.from(event, payload);
    }
}
