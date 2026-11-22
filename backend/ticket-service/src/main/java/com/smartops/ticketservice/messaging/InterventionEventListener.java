package com.smartops.ticketservice.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.ticketservice.config.CorrelationIdFilter;
import com.smartops.ticketservice.service.InterventionEventHandler;
import com.smartops.ticketservice.support.EventEnvelope;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Une exception levée ici déclenche les retries (3 tentatives) puis l'envoi du message en DLQ
 * (ticket.intervention-events.dlq) : aucune perte silencieuse, aucune boucle infinie.
 */
@Component
public class InterventionEventListener {

    private final ObjectMapper objectMapper;
    private final InterventionEventHandler handler;

    public InterventionEventListener(ObjectMapper objectMapper, InterventionEventHandler handler) {
        this.objectMapper = objectMapper;
        this.handler = handler;
    }

    @RabbitListener(queues = "ticket.intervention-events")
    public void onMessage(Message message) {
        EventEnvelope event = EventEnvelope.parse(objectMapper, new String(message.getBody(), StandardCharsets.UTF_8));
        if (event.correlationId() != null) {
            MDC.put(CorrelationIdFilter.MDC_KEY, event.correlationId());
        }
        try {
            handler.handle(event);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }
}
