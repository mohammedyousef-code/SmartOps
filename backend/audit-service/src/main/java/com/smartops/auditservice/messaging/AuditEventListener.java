package com.smartops.auditservice.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.auditservice.config.CorrelationIdFilter;
import com.smartops.auditservice.service.AuditService;
import com.smartops.auditservice.support.EventEnvelope;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/** Reçoit TOUS les événements (binding « # ») et les journalise. Échec persistant -> audit.all-events.dlq. */
@Component
public class AuditEventListener {

    private final ObjectMapper objectMapper;
    private final AuditService service;

    public AuditEventListener(ObjectMapper objectMapper, AuditService service) {
        this.objectMapper = objectMapper;
        this.service = service;
    }

    @RabbitListener(queues = "audit.all-events")
    public void onMessage(Message message) {
        EventEnvelope event = EventEnvelope.parse(objectMapper, new String(message.getBody(), StandardCharsets.UTF_8));
        if (event.correlationId() != null) {
            MDC.put(CorrelationIdFilter.MDC_KEY, event.correlationId());
        }
        try {
            service.record(event, message.getMessageProperties().getReceivedRoutingKey());
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }
}
