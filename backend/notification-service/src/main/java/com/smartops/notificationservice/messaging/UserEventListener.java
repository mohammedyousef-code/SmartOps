package com.smartops.notificationservice.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.notificationservice.config.CorrelationIdFilter;
import com.smartops.notificationservice.service.UserEventHandler;
import com.smartops.notificationservice.support.EventEnvelope;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class UserEventListener {

    private final ObjectMapper objectMapper;
    private final UserEventHandler handler;

    public UserEventListener(ObjectMapper objectMapper, UserEventHandler handler) {
        this.objectMapper = objectMapper;
        this.handler = handler;
    }

    @RabbitListener(queues = "notification.user-events")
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
