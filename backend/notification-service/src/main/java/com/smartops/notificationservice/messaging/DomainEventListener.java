package com.smartops.notificationservice.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.notificationservice.config.CorrelationIdFilter;
import com.smartops.notificationservice.service.NotificationService;
import com.smartops.notificationservice.support.EventEnvelope;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Consomme les événements métier. Une exception (message empoisonné, base indisponible...) déclenche 3 tentatives
 * puis l'envoi en DLQ (notification.domain-events.dlq) pour examen et rejeu.
 */
@Component
public class DomainEventListener {

    private final ObjectMapper objectMapper;
    private final NotificationService service;

    public DomainEventListener(ObjectMapper objectMapper, NotificationService service) {
        this.objectMapper = objectMapper;
        this.service = service;
    }

    @RabbitListener(queues = "notification.domain-events")
    public void onMessage(Message message) {
        EventEnvelope event = EventEnvelope.parse(objectMapper, new String(message.getBody(), StandardCharsets.UTF_8));
        if (event.correlationId() != null) {
            MDC.put(CorrelationIdFilter.MDC_KEY, event.correlationId());
        }
        try {
            service.handle(event);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }
}
