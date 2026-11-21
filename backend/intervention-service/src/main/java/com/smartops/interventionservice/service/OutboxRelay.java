package com.smartops.interventionservice.service;

import com.smartops.interventionservice.config.RabbitConfig;
import com.smartops.interventionservice.domain.OutboxEvent;
import com.smartops.interventionservice.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.MessagePropertiesBuilder;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Publie sur RabbitMQ les événements en attente dans l'outbox (au moins une fois, dans l'ordre).
 * Si le broker est indisponible, les événements restent en base et sont republiés au retour du broker :
 * la création de tickets n'est jamais bloquée par RabbitMQ.
 * Les consommateurs doivent être idempotents (un événement peut être livré deux fois).
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository outbox;
    private final RabbitTemplate rabbitTemplate;
    private volatile boolean brokerDown = false;

    public OutboxRelay(OutboxEventRepository outbox, RabbitTemplate rabbitTemplate) {
        this.outbox = outbox;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${smartops.outbox.relay-interval-ms:1000}")
    public void relay() {
        List<OutboxEvent> batch = outbox.findTop50ByPublishedAtIsNullOrderByIdAsc();
        for (OutboxEvent event : batch) {
            try {
                publish(event);
                event.markPublished(Instant.now());
                outbox.save(event);
                if (brokerDown) {
                    brokerDown = false;
                    log.info("RabbitMQ de nouveau joignable : publication des événements en attente");
                }
            } catch (Exception e) {
                if (!brokerDown) {
                    brokerDown = true;
                    log.warn("Publication RabbitMQ impossible ({}). Les événements restent dans l'outbox.", e.toString());
                }
                return; // on conserve l'ordre : on réessaiera au prochain tour
            }
        }
    }

    private void publish(OutboxEvent event) throws Exception {
        MessageProperties properties = MessagePropertiesBuilder.newInstance()
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(event.getEventId())
                .setCorrelationId(event.getCorrelationId())
                .setType(event.getEventType())
                .build();
        Message message = MessageBuilder.withBody(event.getPayload().getBytes(StandardCharsets.UTF_8))
                .andProperties(properties)
                .build();

        CorrelationData correlation = new CorrelationData(event.getEventId());
        rabbitTemplate.send(RabbitConfig.EVENTS_EXCHANGE, event.getRoutingKey(), message, correlation);
        CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
        if (!confirm.isAck()) {
            throw new IllegalStateException("Message non confirmé par le broker : " + confirm.getReason());
        }
    }
}
