package com.smartops.ticketservice.service;

import com.smartops.ticketservice.config.AppProperties;
import com.smartops.ticketservice.config.CorrelationIdFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/** Tâches périodiques : surveillance SLA et clôture automatique des tickets résolus. */
@Component
public class TicketScheduler {

    private static final Logger log = LoggerFactory.getLogger(TicketScheduler.class);

    private final SlaService slaService;
    private final TicketWorkflowService workflow;
    private final AppProperties properties;

    public TicketScheduler(SlaService slaService, TicketWorkflowService workflow, AppProperties properties) {
        this.slaService = slaService;
        this.workflow = workflow;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${smartops.sla.monitor-interval-ms:60000}", initialDelay = 20000)
    public void monitorSla() {
        MDC.put(CorrelationIdFilter.MDC_KEY, UUID.randomUUID().toString());
        try {
            slaService.runMonitor(Instant.now());
        } catch (Exception e) {
            log.error("Échec de la surveillance SLA (nouvelle tentative au prochain cycle)", e);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    @Scheduled(fixedDelayString = "${smartops.tickets.auto-close-interval-ms:600000}", initialDelay = 30000)
    public void autoCloseResolved() {
        MDC.put(CorrelationIdFilter.MDC_KEY, UUID.randomUUID().toString());
        try {
            int closed = workflow.autoCloseResolved(Instant.now(), properties.tickets().autoCloseAfter());
            if (closed > 0) {
                log.info("{} ticket(s) résolu(s) clos automatiquement", closed);
            }
        } catch (Exception e) {
            log.error("Échec de la clôture automatique (nouvelle tentative au prochain cycle)", e);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }
}
