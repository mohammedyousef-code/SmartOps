package com.smartops.ticketservice.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.ticketservice.config.CorrelationIdFilter;
import com.smartops.ticketservice.service.AiResultsHandler;
import com.smartops.ticketservice.support.EventEnvelope;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/** Échec persistant -> 3 tentatives puis DLQ (ticket.ai-results.dlq). */
@Component
public class AiResultsListener {

    private final ObjectMapper objectMapper;
    private final AiResultsHandler handler;

    public AiResultsListener(ObjectMapper objectMapper, AiResultsHandler handler) {
        this.objectMapper = objectMapper;
        this.handler = handler;
    }

    @RabbitListener(queues = "ticket.ai-results")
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
