package com.smartops.ticketservice.service;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.SlaPolicy;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.dto.SlaPolicyRequest;
import com.smartops.ticketservice.dto.SlaPolicyResponse;
import com.smartops.ticketservice.exception.BadRequestException;
import com.smartops.ticketservice.repository.SlaPolicyRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import com.smartops.ticketservice.support.Events;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class SlaService {

    private static final Logger log = LoggerFactory.getLogger(SlaService.class);
    private static final List<TicketStatus> MONITORED =
            List.of(TicketStatus.OPEN, TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS, TicketStatus.REOPENED);

    private final SlaPolicyRepository policies;
    private final TicketRepository tickets;
    private final OutboxService outbox;

    public SlaService(SlaPolicyRepository policies, TicketRepository tickets, OutboxService outbox) {
        this.policies = policies;
        this.tickets = tickets;
        this.outbox = outbox;
    }

    @Transactional(readOnly = true)
    public List<SlaPolicyResponse> list() {
        return policies.findAll().stream()
                .sorted(Comparator.comparing(SlaPolicy::getPriority).reversed())
                .map(SlaPolicyResponse::from)
                .toList();
    }

    /** Les nouvelles valeurs s'appliquent aux nouveaux tickets (et aux changements de priorité). */
    @Transactional
    public SlaPolicyResponse update(Priority priority, SlaPolicyRequest request) {
        if (request.resolutionMinutes() < request.responseMinutes()) {
            throw new BadRequestException("Le délai de résolution doit être supérieur ou égal au délai de réponse");
        }
        SlaPolicy policy = policyFor(priority);
        policy.setResponseMinutes(request.responseMinutes());
        policy.setResolutionMinutes(request.resolutionMinutes());
        policy.setWarningThresholdPct(request.warningThresholdPct());
        return SlaPolicyResponse.from(policy);
    }

    public SlaPolicy policyFor(Priority priority) {
        return policies.findById(priority)
                .orElseThrow(() -> new IllegalStateException("Politique SLA manquante pour " + priority));
    }

    /** (Re)démarre l'horloge SLA : création, réouverture. */
    public void start(Ticket ticket, Instant now) {
        ticket.setSlaStartedAt(now);
        ticket.setFirstResponseAt(null);
        ticket.setSlaPausedAt(null);
        applyPolicy(ticket);
    }

    /** Recalcule les échéances d'après la priorité courante, à partir du début de l'horloge SLA. */
    public void applyPolicy(Ticket ticket) {
        SlaPolicy policy = policyFor(ticket.getPriority());
        ticket.setSlaResponseDue(ticket.getSlaStartedAt().plus(policy.getResponseMinutes(), ChronoUnit.MINUTES));
        ticket.setSlaResolutionDue(ticket.getSlaStartedAt().plus(policy.getResolutionMinutes(), ChronoUnit.MINUTES));
        ticket.setSlaWarningSent(false);
        ticket.setSlaBreached(false);
    }

    public void pause(Ticket ticket, Instant now) {
        ticket.setSlaPausedAt(now);
    }

    /** À la reprise, les échéances sont décalées de la durée de la pause. */
    public void resume(Ticket ticket, Instant now) {
        if (ticket.getSlaPausedAt() == null) {
            return;
        }
        Duration paused = Duration.between(ticket.getSlaPausedAt(), now);
        ticket.setSlaResponseDue(ticket.getSlaResponseDue().plus(paused));
        ticket.setSlaResolutionDue(ticket.getSlaResolutionDue().plus(paused));
        ticket.setSlaPausedAt(null);
    }

    /** Surveille les échéances : avertissement à X % du délai, escalade au dépassement. */
    @Transactional
    public void runMonitor(Instant now) {
        Map<Priority, SlaPolicy> cache = new EnumMap<>(Priority.class);
        for (Ticket t : tickets.findByStatusInAndSlaPausedAtIsNullAndSlaBreachedFalse(MONITORED)) {
            SlaPolicy policy = cache.computeIfAbsent(t.getPriority(), this::policyFor);
            SlaEvaluator.Result result = SlaEvaluator.evaluate(t.getSlaStartedAt(), t.getSlaResponseDue(),
                    t.getSlaResolutionDue(), t.getFirstResponseAt(), t.isSlaWarningSent(),
                    policy.getWarningThresholdPct(), now);
            switch (result) {
                case RESPONSE_BREACHED, RESOLUTION_BREACHED -> {
                    t.setSlaBreached(true);
                    Map<String, Object> data = Events.base(t);
                    data.put("reason", result.name());
                    data.put("slaResponseDue", t.getSlaResponseDue().toString());
                    data.put("slaResolutionDue", t.getSlaResolutionDue().toString());
                    outbox.record("IncidentEscalated", "incident.escalated", t.getId(), data);
                    log.warn("SLA dépassé pour le ticket {} ({})", t.getReference(), result);
                }
                case WARNING -> {
                    t.setSlaWarningSent(true);
                    Map<String, Object> data = Events.base(t);
                    data.put("slaResolutionDue", t.getSlaResolutionDue().toString());
                    outbox.record("SlaDeadlineApproaching", "sla.warning", t.getId(), data);
                }
                case OK -> {
                    // rien à signaler
                }
            }
        }
    }
}
