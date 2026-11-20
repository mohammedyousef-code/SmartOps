package com.smartops.ticketservice.service;

import com.smartops.ticketservice.domain.Category;
import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.domain.TicketStatusHistory;
import com.smartops.ticketservice.dto.ClassificationRequest;
import com.smartops.ticketservice.dto.CreateTicketRequest;
import com.smartops.ticketservice.dto.EstimateRequest;
import com.smartops.ticketservice.dto.HistoryResponse;
import com.smartops.ticketservice.dto.PageResponse;
import com.smartops.ticketservice.dto.TicketFilter;
import com.smartops.ticketservice.dto.TicketResponse;
import com.smartops.ticketservice.exception.BadRequestException;
import com.smartops.ticketservice.exception.ConflictException;
import com.smartops.ticketservice.exception.NotFoundException;
import com.smartops.ticketservice.repository.CategoryRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import com.smartops.ticketservice.repository.TicketStatusHistoryRepository;
import com.smartops.ticketservice.support.CurrentUser;
import com.smartops.ticketservice.support.Events;
import com.smartops.ticketservice.support.TicketAccess;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
public class TicketService {

    private static final List<TicketStatus> ACTIVE_STATUSES = List.of(
            TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS, TicketStatus.PENDING, TicketStatus.REOPENED);

    private final TicketRepository tickets;
    private final CategoryRepository categories;
    private final TicketStatusHistoryRepository history;
    private final SlaService sla;
    private final OutboxService outbox;

    public TicketService(TicketRepository tickets, CategoryRepository categories,
                         TicketStatusHistoryRepository history, SlaService sla, OutboxService outbox) {
        this.tickets = tickets;
        this.categories = categories;
        this.history = history;
        this.sla = sla;
        this.outbox = outbox;
    }

    @Transactional
    public TicketResponse create(CreateTicketRequest request, CurrentUser user) {
        Category category = categories.findById(request.categoryId())
                .filter(Category::isActive)
                .orElseThrow(() -> new NotFoundException("Catégorie introuvable ou inactive : " + request.categoryId()));
        Priority priority = request.priority() == null ? Priority.MEDIUM : request.priority();
        Instant now = Instant.now();

        Ticket ticket = new Ticket(request.title().trim(), request.description().trim(), category,
                request.departmentId(), priority, user.id(), user.email());
        sla.start(ticket, now);
        ticket = tickets.save(ticket);
        ticket.setReference(String.format("TCK-%d-%06d", now.atZone(ZoneOffset.UTC).getYear(), ticket.getId()));

        history.save(new TicketStatusHistory(ticket.getId(), null, TicketStatus.OPEN, user.id(),
                "Création du ticket", now));

        // La description est incluse : le service IA en a besoin pour analyser l'incident
        Map<String, Object> data = Events.base(ticket);
        data.put("description", ticket.getDescription());
        data.put("createdAt", ticket.getCreatedAt() == null ? now.toString() : ticket.getCreatedAt().toString());
        outbox.record("TicketCreated", "ticket.created", ticket.getId(), data);
        return TicketResponse.from(ticket);
    }

    @Transactional(readOnly = true)
    public Ticket findEntity(Long id) {
        return tickets.findById(id).orElseThrow(() -> new NotFoundException("Ticket introuvable : " + id));
    }

    @Transactional(readOnly = true)
    public TicketResponse get(Long id, CurrentUser user) {
        Ticket ticket = findEntity(id);
        TicketAccess.assertCanView(ticket, user);
        return TicketResponse.from(ticket);
    }

    /**
     * Liste paginée, limitée selon le rôle : admin/manager voient tout ; un technicien voit ses tickets assignés
     * et ceux qu'il a créés ; tout autre rôle ne voit que les tickets qu'il a créés.
     */
    @Transactional(readOnly = true)
    public PageResponse<TicketResponse> search(CurrentUser user, TicketFilter filter, Pageable pageable) {
        Specification<Ticket> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!user.isStaff()) {
                if (user.isTechnician()) {
                    predicates.add(cb.or(cb.equal(root.get("assignedTo"), user.id()),
                            cb.equal(root.get("createdBy"), user.id())));
                } else {
                    predicates.add(cb.equal(root.get("createdBy"), user.id()));
                }
            }
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.priority() != null) {
                predicates.add(cb.equal(root.get("priority"), filter.priority()));
            }
            if (filter.categoryId() != null) {
                predicates.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            }
            if (filter.departmentId() != null) {
                predicates.add(cb.equal(root.get("departmentId"), filter.departmentId()));
            }
            if (filter.assignedTo() != null) {
                predicates.add(cb.equal(root.get("assignedTo"), filter.assignedTo()));
            }
            if (filter.createdBy() != null) {
                predicates.add(cb.equal(root.get("createdBy"), filter.createdBy()));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                String like = "%" + filter.q().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("title")), like),
                        cb.like(cb.lower(root.get("reference")), like)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<Ticket> page = tickets.findAll(spec, pageable);
        return PageResponse.from(page.map(TicketResponse::from));
    }

    @Transactional(readOnly = true)
    public List<HistoryResponse> history(Long id, CurrentUser user) {
        Ticket ticket = findEntity(id);
        TicketAccess.assertCanView(ticket, user);
        return history.findByTicketIdOrderByIdAsc(id).stream().map(HistoryResponse::from).toList();
    }

    /** Catégorie, priorité, département : administrateur. Un changement de priorité recalcule le SLA. */
    @Transactional
    public TicketResponse updateClassification(Long id, ClassificationRequest request, CurrentUser user) {
        if (request.categoryId() == null && request.priority() == null && request.departmentId() == null) {
            throw new BadRequestException("Aucune modification demandée");
        }
        Ticket ticket = findEntity(id);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("Un ticket clos ne peut plus être modifié");
        }

        Map<String, Object> changes = new LinkedHashMap<>();
        if (request.categoryId() != null && !request.categoryId().equals(ticket.getCategory().getId())) {
            Category category = categories.findById(request.categoryId())
                    .filter(Category::isActive)
                    .orElseThrow(() -> new NotFoundException("Catégorie introuvable ou inactive : " + request.categoryId()));
            changes.put("category", Events.data("from", ticket.getCategory().getCode(), "to", category.getCode()));
            ticket.setCategory(category);
        }
        if (request.priority() != null && request.priority() != ticket.getPriority()) {
            changes.put("priority", Events.data("from", ticket.getPriority().name(), "to", request.priority().name()));
            ticket.setPriority(request.priority());
            sla.applyPolicy(ticket);
        }
        if (request.departmentId() != null && !request.departmentId().equals(ticket.getDepartmentId())) {
            changes.put("departmentId", Events.data("from", ticket.getDepartmentId(), "to", request.departmentId()));
            ticket.setDepartmentId(request.departmentId());
        }

        if (!changes.isEmpty()) {
            Map<String, Object> data = Events.base(ticket);
            data.put("changes", changes);
            data.put("actorId", user.id());
            outbox.record("TicketUpdated", "ticket.updated", ticket.getId(), data);
        }
        return TicketResponse.from(ticket);
    }

    /** Estimation de résolution : technicien assigné ou administrateur. */
    @Transactional
    public TicketResponse updateEstimate(Long id, EstimateRequest request, CurrentUser user) {
        Ticket ticket = findEntity(id);
        if (!user.isAdmin() && !TicketAccess.isAssignee(ticket, user)) {
            throw new AccessDeniedException("Seul le technicien assigné ou un administrateur peut estimer la résolution");
        }
        if (!Objects.equals(ticket.getEstimatedResolutionMinutes(), request.minutes())) {
            Map<String, Object> data = Events.base(ticket);
            data.put("changes", Events.data("estimatedResolutionMinutes",
                    Events.data("from", ticket.getEstimatedResolutionMinutes(), "to", request.minutes())));
            data.put("actorId", user.id());
            ticket.setEstimatedResolutionMinutes(request.minutes());
            outbox.record("TicketUpdated", "ticket.updated", ticket.getId(), data);
        }
        return TicketResponse.from(ticket);
    }

    /** Nombre de tickets actifs par technicien (charge de travail). */
    @Transactional(readOnly = true)
    public Map<Long, Long> activeWorkload() {
        Map<Long, Long> workload = new LinkedHashMap<>();
        for (Object[] row : tickets.countActiveByAssignee(ACTIVE_STATUSES)) {
            workload.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return workload;
    }
}
