package com.smartops.userservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.userservice.config.CorrelationIdFilter;
import com.smartops.userservice.domain.OutboxEvent;
import com.smartops.userservice.repository.OutboxEventRepository;
import com.smartops.userservice.support.Events;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Pattern « transactional outbox » : l'événement est écrit dans la MÊME transaction que le changement métier.
 * Il est publié ensuite sur RabbitMQ par {@link OutboxRelay}. MANDATORY interdit d'appeler cette méthode
 * hors transaction (ce qui casserait la garantie).
 */
@Service
public class OutboxService {

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String eventType, String routingKey, Long aggregateId, Map<String, Object> data) {
        String eventId = UUID.randomUUID().toString();
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId == null) {
            correlationId = UUID.randomUUID().toString();
        }
        Map<String, Object> envelope = Events.data(
                "eventId", eventId,
                "eventType", eventType,
                "version", 1,
                "occurredAt", Instant.now().toString(),
                "correlationId", correlationId,
                "producer", "user-service",
                "data", data);
        try {
            String payload = objectMapper.writeValueAsString(envelope);
            repository.save(new OutboxEvent(eventId, "User", String.valueOf(aggregateId), eventType,
                    routingKey, payload, correlationId));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Sérialisation de l'événement impossible", e);
        }
    }
}
