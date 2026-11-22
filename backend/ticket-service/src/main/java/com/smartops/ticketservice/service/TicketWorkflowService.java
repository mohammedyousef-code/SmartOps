package com.smartops.ticketservice.service;

import com.smartops.ticketservice.client.TechnicianInfo;
import com.smartops.ticketservice.domain.AssignmentRejection;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketStateMachine;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.domain.TicketStatusHistory;
import com.smartops.ticketservice.dto.ActionRequest;
import com.smartops.ticketservice.dto.TicketResponse;
import com.smartops.ticketservice.exception.BadRequestException;
import com.smartops.ticketservice.exception.ConflictException;
import com.smartops.ticketservice.exception.NotFoundException;
import com.smartops.ticketservice.repository.AssignmentRejectionRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import com.smartops.ticketservice.repository.TicketStatusHistoryRepository;
import com.smartops.ticketservice.support.CurrentUser;
import com.smartops.ticketservice.support.Events;
import com.smartops.ticketservice.support.TicketAccess;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Cycle de vie : actions des utilisateurs, assignation, clôture automatique. */
@Service
public class TicketWorkflowService {

    private static final Set<TicketStatus> ASSIGNABLE =
            EnumSet.of(TicketStatus.OPEN, TicketStatus.ASSIGNED, TicketStatus.REOPENED);

    private final TicketRepository tickets;
    private final TicketStatusHistoryRepository history;
    private final AssignmentRejectionRepository rejections;
    private final OutboxService outbox;
    private final SlaService sla;

    public TicketWorkflowService(TicketRepository tickets, TicketStatusHistoryRepository history,
                                 AssignmentRejectionRepository rejections, OutboxService outbox, SlaService sla) {
        this.tickets = tickets;
        this.history = history;
        this.rejections = rejections;
        this.outbox = outbox;
        this.sla = sla;
    }

    @Transactional
    public TicketResponse performAction(Long id, ActionRequest request, CurrentUser user) {
        Ticket ticket = tickets.findById(id).orElseThrow(() -> new NotFoundException("Ticket introuvable : " + id));
        TicketAccess.assertCanView(ticket, user);
        Instant now = Instant.now();

        switch (request.action()) {
            case ACCEPT -> {
                requireAssignee(ticket, user);
                requireStatus(ticket, TicketStatus.ASSIGNED, TicketStatus.REOPENED);
                if (ticket.getFirstResponseAt() == null) {
                    ticket.setFirstResponseAt(now);
                }
                moveTo(ticket, TicketStatus.IN_PROGRESS, user.id(), request.reason(), now);
            }
            case REJECT -> {
                requireAssignee(ticket, user);
                requireStatus(ticket, TicketStatus.ASSIGNED);
                String reason = requireReason(request.reason(), "Un motif est obligatoire pour refuser une assignation");
                rejections.save(new AssignmentRejection(ticket.getId(), user.id(), reason, now));
                ticket.setAssignedTo(null);
                moveTo(ticket, TicketStatus.OPEN, user.id(), "Assignation refusée : " + reason, now);
            }
            case HOLD -> {
                requireAssignee(ticket, user);
                requireStatus(ticket, TicketStatus.IN_PROGRESS);
                String reason = requireReason(request.reason(), "Un motif est obligatoire pour mettre le ticket en attente");
                sla.pause(ticket, now);
                moveTo(ticket, TicketStatus.PENDING, user.id(), reason, now);
            }
            case RESUME -> {
                requireAssignee(ticket, user);
                requireStatus(ticket, TicketStatus.PENDING);
                sla.resume(ticket, now);
                moveTo(ticket, TicketStatus.IN_PROGRESS, user.id(), request.reason(), now);
            }
            case RESOLVE -> {
                requireAssignee(ticket, user);
                requireStatus(ticket, TicketStatus.IN_PROGRESS);
                String details = requireReason(request.resolutionDetails(), "Les détails de résolution sont obligatoires");
                ticket.setResolutionDetails(details);
                ticket.setResolvedAt(now);
                moveTo(ticket, TicketStatus.RESOLVED, user.id(), "Ticket résolu", now);
                Map<String, Object> data = Events.base(ticket);
                data.put("resolutionDetails", details);
                data.put("resolvedBy", user.id());
                outbox.record("TicketResolved", "ticket.resolved", ticket.getId(), data);
            }
            case CONFIRM -> {
                requireCreatorOrAdmin(ticket, user);
                requireStatus(ticket, TicketStatus.RESOLVED);
                ticket.setClosedAt(now);
                moveTo(ticket, TicketStatus.CLOSED, user.id(), "Résolution confirmée", now);
            }
            case REOPEN -> {
                if (!TicketAccess.isCreator(ticket, user)) {
                    throw new AccessDeniedException("Seul le créateur du ticket peut le rouvrir");
                }
                requireStatus(ticket, TicketStatus.RESOLVED);
                String reason = requireReason(request.reason(), "Un motif est obligatoire pour rouvrir un ticket");
                ticket.setReopenCount(ticket.getReopenCount() + 1);
                ticket.setResolvedAt(null);
                sla.start(ticket, now);   // nouvelle période SLA
                moveTo(ticket, TicketStatus.REOPENED, user.id(), reason, now);
            }
            case CANCEL -> {
                requireCreatorOrAdmin(ticket, user);
                requireStatus(ticket, TicketStatus.OPEN);
                ticket.setClosedAt(now);
                moveTo(ticket, TicketStatus.CLOSED, user.id(), "Ticket annulé", now);
            }
        }
        return TicketResponse.from(ticket);
    }

    /** Appelé par AssignmentService APRÈS la vérification du technicien auprès du user-service. */
    @Transactional
    public TicketResponse applyAssignment(Long ticketId, TechnicianInfo technician, CurrentUser admin) {
        Ticket ticket = tickets.findById(ticketId)
                .orElseThrow(() -> new NotFoundException("Ticket introuvable : " + ticketId));
        if (!ASSIGNABLE.contains(ticket.getStatus())) {
            throw new ConflictException("Un ticket au statut " + ticket.getStatus() + " ne peut pas être (ré)assigné");
        }
        Instant now = Instant.now();
        Long previous = ticket.getAssignedTo();
        ticket.setAssignedTo(technician.userId());
        if (ticket.getStatus() != TicketStatus.ASSIGNED) {
            moveTo(ticket, TicketStatus.ASSIGNED, admin.id(), "Assigné à " + technician.email(), now);
        }
        Map<String, Object> data = Events.base(ticket);
        data.put("technicianId", technician.userId());
        data.put("technicianEmail", technician.email());
        data.put("previousTechnicianId", previous);
        data.put("assignedBy", admin.id());
        outbox.record("TicketAssigned", "ticket.assigned", ticket.getId(), data);
        return TicketResponse.from(ticket);
    }

    /** Clôture les tickets résolus sans réponse du créateur depuis plus de {@code autoCloseAfter}. */
    @Transactional
    public int autoCloseResolved(Instant now, Duration autoCloseAfter) {
        int closed = 0;
        for (Ticket ticket : tickets.findByStatusAndResolvedAtBefore(TicketStatus.RESOLVED, now.minus(autoCloseAfter))) {
            ticket.setClosedAt(now);
            moveTo(ticket, TicketStatus.CLOSED, null, "Clôture automatique (aucune réponse du demandeur)", now);
            closed++;
        }
        return closed;
    }

    /**
     * Déclenché par l'événement InterventionStarted : si le ticket est assigné à ce technicien et pas encore en cours,
     * il passe en IN_PROGRESS (équivalent d'un ACCEPT implicite). Renvoie false si rien n'était à faire.
     */
    @Transactional
    public boolean startFromIntervention(Long ticketId, Long technicianId, Instant now) {
        Ticket ticket = tickets.findById(ticketId).orElse(null);
        if (ticket == null || !technicianId.equals(ticket.getAssignedTo())
                || (ticket.getStatus() != TicketStatus.ASSIGNED && ticket.getStatus() != TicketStatus.REOPENED)) {
            return false;
        }
        if (ticket.getFirstResponseAt() == null) {
            ticket.setFirstResponseAt(now);
        }
        moveTo(ticket, TicketStatus.IN_PROGRESS, null, "Intervention démarrée", now);
        return true;
    }

    private void moveTo(Ticket ticket, TicketStatus to, Long actorId, String reason, Instant now) {
        TicketStatus from = ticket.getStatus();
        TicketStateMachine.assertTransition(from, to);
        ticket.setStatus(to);
        history.save(new TicketStatusHistory(ticket.getId(), from, to, actorId, reason, now));

        Map<String, Object> data = Events.base(ticket);
        data.put("changes", Events.data("status", Events.data("from", from.name(), "to", to.name())));
        data.put("reason", reason);
        data.put("actorId", actorId);
        outbox.record("TicketUpdated", "ticket.updated", ticket.getId(), data);
    }

    private static void requireAssignee(Ticket ticket, CurrentUser user) {
        if (!TicketAccess.isAssignee(ticket, user)) {
            throw new AccessDeniedException("Seul le technicien assigné peut effectuer cette action");
        }
    }

    private static void requireCreatorOrAdmin(Ticket ticket, CurrentUser user) {
        if (!user.isAdmin() && !TicketAccess.isCreator(ticket, user)) {
            throw new AccessDeniedException("Seul le créateur du ticket ou un administrateur peut effectuer cette action");
        }
    }

    private static void requireStatus(Ticket ticket, TicketStatus... allowed) {
        for (TicketStatus status : allowed) {
            if (ticket.getStatus() == status) {
                return;
            }
        }
        throw new ConflictException("Action impossible : le ticket est au statut " + ticket.getStatus());
    }

    private static String requireReason(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(message);
        }
        return value.trim();
    }
}
