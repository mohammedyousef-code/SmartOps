package com.smartops.interventionservice.service;

import com.smartops.interventionservice.client.TicketInfo;
import com.smartops.interventionservice.client.TicketServiceClient;
import com.smartops.interventionservice.domain.Intervention;
import com.smartops.interventionservice.domain.InterventionAction;
import com.smartops.interventionservice.domain.InterventionStatus;
import com.smartops.interventionservice.dto.CompleteRequest;
import com.smartops.interventionservice.dto.CreateInterventionRequest;
import com.smartops.interventionservice.dto.InterventionResponse;
import com.smartops.interventionservice.dto.PageResponse;
import com.smartops.interventionservice.dto.UpdateInterventionRequest;
import com.smartops.interventionservice.exception.ConflictException;
import com.smartops.interventionservice.exception.NotFoundException;
import com.smartops.interventionservice.repository.InterventionActionRepository;
import com.smartops.interventionservice.repository.InterventionRepository;
import com.smartops.interventionservice.support.CurrentUser;
import com.smartops.interventionservice.support.Events;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class InterventionService {

    /** Statuts de ticket pour lesquels une intervention a un sens (le ticket est assigné et pas encore résolu). */
    private static final Set<String> WORKABLE_TICKET_STATUSES = Set.of("ASSIGNED", "IN_PROGRESS", "PENDING", "REOPENED");

    private final InterventionRepository interventions;
    private final InterventionActionRepository actions;
    private final TicketServiceClient ticketClient;
    private final OutboxService outbox;
    private final TransactionTemplate transaction;

    public InterventionService(InterventionRepository interventions, InterventionActionRepository actions,
                               TicketServiceClient ticketClient, OutboxService outbox,
                               TransactionTemplate transaction) {
        this.interventions = interventions;
        this.actions = actions;
        this.ticketClient = ticketClient;
        this.outbox = outbox;
        this.transaction = transaction;
    }

    /**
     * Création : le ticket doit être assigné au technicien qui crée l'intervention. La vérification (appel réseau)
     * est faite HORS transaction ; l'écriture en base se fait ensuite dans une transaction courte.
     */
    public InterventionResponse create(CreateInterventionRequest request, CurrentUser user, String bearerToken) {
        TicketInfo ticket = ticketClient.getTicket(request.ticketId(), bearerToken);
        if (ticket.assignedTo() == null || !ticket.assignedTo().equals(user.id())) {
            throw new AccessDeniedException("Ce ticket n'est pas assigné à votre compte");
        }
        if (!WORKABLE_TICKET_STATUSES.contains(ticket.status())) {
            throw new ConflictException("Aucune intervention possible sur un ticket au statut " + ticket.status());
        }
        Intervention saved = transaction.execute(status -> interventions.save(new Intervention(
                ticket.id(), ticket.reference(), user.id(), user.email(), request.description().trim())));
        return InterventionResponse.detail(saved, List.of());
    }

    @Transactional(readOnly = true)
    public InterventionResponse get(Long id, CurrentUser user) {
        Intervention intervention = find(id);
        assertCanView(intervention, user);
        return InterventionResponse.detail(intervention, actions.findByInterventionIdOrderByIdAsc(id));
    }

    /** Un technicien ne voit que ses interventions ; admin et manager voient tout. */
    @Transactional(readOnly = true)
    public PageResponse<InterventionResponse> search(Long ticketId, InterventionStatus status, Long technicianId,
                                                     CurrentUser user, Pageable pageable) {
        Specification<Intervention> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!user.isStaff()) {
                predicates.add(cb.equal(root.get("technicianId"), user.id()));
            } else if (technicianId != null) {
                predicates.add(cb.equal(root.get("technicianId"), technicianId));
            }
            if (ticketId != null) {
                predicates.add(cb.equal(root.get("ticketId"), ticketId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<Intervention> page = interventions.findAll(spec, pageable);
        return PageResponse.from(page.map(InterventionResponse::summary));
    }

    @Transactional
    public InterventionResponse update(Long id, UpdateInterventionRequest request, CurrentUser user) {
        Intervention intervention = find(id);
        assertOwnerOrAdmin(intervention, user);
        if (intervention.getStatus().isFinal()) {
            throw new ConflictException("Une intervention terminée ou annulée ne peut plus être modifiée");
        }
        intervention.setDescription(request.description().trim());
        intervention.setComments(request.comments() == null ? null : request.comments().trim());
        return InterventionResponse.detail(intervention, actions.findByInterventionIdOrderByIdAsc(id));
    }

    @Transactional
    public InterventionResponse start(Long id, CurrentUser user) {
        Intervention intervention = find(id);
        assertOwner(intervention, user);
        moveTo(intervention, InterventionStatus.IN_PROGRESS);
        Instant now = Instant.now();
        intervention.setStartedAt(now);
        outbox.record("InterventionStarted", "intervention.started", intervention.getId(), eventData(intervention));
        return InterventionResponse.detail(intervention, actions.findByInterventionIdOrderByIdAsc(id));
    }

    @Transactional
    public InterventionResponse addAction(Long id, String description, CurrentUser user) {
        Intervention intervention = find(id);
        assertOwner(intervention, user);
        if (intervention.getStatus() != InterventionStatus.IN_PROGRESS) {
            throw new ConflictException("Les actions ne peuvent être ajoutées que pendant l'intervention (statut IN_PROGRESS)");
        }
        actions.save(new InterventionAction(id, description.trim(), user.id(), Instant.now()));
        return InterventionResponse.detail(intervention, actions.findByInterventionIdOrderByIdAsc(id));
    }

    @Transactional
    public InterventionResponse complete(Long id, CompleteRequest request, CurrentUser user) {
        Intervention intervention = find(id);
        assertOwner(intervention, user);
        moveTo(intervention, InterventionStatus.COMPLETED);
        intervention.setEndedAt(Instant.now());
        intervention.setResolutionReport(request.resolutionReport().trim());
        if (request.comments() != null && !request.comments().isBlank()) {
            intervention.setComments(request.comments().trim());
        }
        Map<String, Object> data = eventData(intervention);
        data.put("resolutionReport", intervention.getResolutionReport());
        data.put("durationMinutes", intervention.durationMinutes());
        outbox.record("InterventionCompleted", "intervention.completed", intervention.getId(), data);
        return InterventionResponse.detail(intervention, actions.findByInterventionIdOrderByIdAsc(id));
    }

    @Transactional
    public InterventionResponse cancel(Long id, String reason, CurrentUser user) {
        Intervention intervention = find(id);
        assertOwnerOrAdmin(intervention, user);
        moveTo(intervention, InterventionStatus.CANCELLED);
        intervention.setEndedAt(Instant.now());
        String note = "Annulée : " + reason.trim();
        intervention.setComments(intervention.getComments() == null ? note : intervention.getComments() + "\n" + note);
        Map<String, Object> data = eventData(intervention);
        data.put("reason", reason.trim());
        data.put("cancelledBy", user.id());
        outbox.record("InterventionCancelled", "intervention.cancelled", intervention.getId(), data);
        return InterventionResponse.detail(intervention, actions.findByInterventionIdOrderByIdAsc(id));
    }

    private void moveTo(Intervention intervention, InterventionStatus target) {
        if (!intervention.getStatus().canTransitionTo(target)) {
            throw new ConflictException("Transition impossible : " + intervention.getStatus() + " -> " + target);
        }
        intervention.setStatus(target);
    }

    private Map<String, Object> eventData(Intervention i) {
        return Events.data(
                "interventionId", i.getId(),
                "ticketId", i.getTicketId(),
                "ticketReference", i.getTicketReference(),
                "technicianId", i.getTechnicianId(),
                "technicianEmail", i.getTechnicianEmail(),
                "status", i.getStatus().name(),
                "startedAt", i.getStartedAt() == null ? null : i.getStartedAt().toString(),
                "endedAt", i.getEndedAt() == null ? null : i.getEndedAt().toString());
    }

    private Intervention find(Long id) {
        return interventions.findById(id).orElseThrow(() -> new NotFoundException("Intervention introuvable : " + id));
    }

    private static void assertCanView(Intervention i, CurrentUser user) {
        if (!user.isStaff() && !i.getTechnicianId().equals(user.id())) {
            throw new AccessDeniedException("Accès refusé à cette intervention");
        }
    }

    private static void assertOwner(Intervention i, CurrentUser user) {
        if (!i.getTechnicianId().equals(user.id())) {
            throw new AccessDeniedException("Seul le technicien responsable peut effectuer cette action");
        }
    }

    private static void assertOwnerOrAdmin(Intervention i, CurrentUser user) {
        if (!user.isAdmin() && !i.getTechnicianId().equals(user.id())) {
            throw new AccessDeniedException("Seul le technicien responsable ou un administrateur peut effectuer cette action");
        }
    }
}
