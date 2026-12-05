package com.smartops.ticketservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.ticketservice.domain.AiSuggestion;
import com.smartops.ticketservice.domain.AiSuggestionStatus;
import com.smartops.ticketservice.domain.Category;
import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.dto.AiSuggestionResponse;
import com.smartops.ticketservice.dto.ClassificationRequest;
import com.smartops.ticketservice.dto.TicketResponse;
import com.smartops.ticketservice.exception.ConflictException;
import com.smartops.ticketservice.exception.NotFoundException;
import com.smartops.ticketservice.repository.AiSuggestionRepository;
import com.smartops.ticketservice.repository.CategoryRepository;
import com.smartops.ticketservice.support.CurrentUser;
import com.smartops.ticketservice.support.TicketAccess;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultation et décision sur les suggestions de l'IA. L'IA ne modifie jamais un ticket : un administrateur applique ou ignore. */
@Service
public class AiSuggestionService {

    private final AiSuggestionRepository suggestions;
    private final TicketService ticketService;
    private final CategoryRepository categories;
    private final ObjectMapper objectMapper;

    public AiSuggestionService(AiSuggestionRepository suggestions, TicketService ticketService,
                               CategoryRepository categories, ObjectMapper objectMapper) {
        this.suggestions = suggestions;
        this.ticketService = ticketService;
        this.categories = categories;
        this.objectMapper = objectMapper;
    }

    /** Visible par les administrateurs, les managers et le technicien assigné (pas par le demandeur). */
    @Transactional(readOnly = true)
    public AiSuggestionResponse get(Long ticketId, CurrentUser user) {
        Ticket ticket = ticketService.findEntity(ticketId);
        if (!user.isStaff() && !TicketAccess.isAssignee(ticket, user)) {
            throw new AccessDeniedException("Suggestion réservée aux administrateurs, managers et au technicien assigné");
        }
        return AiSuggestionResponse.from(latest(ticketId), objectMapper);
    }

    @Transactional
    public TicketResponse accept(Long ticketId, CurrentUser admin) {
        AiSuggestion suggestion = pending(ticketId);
        Long categoryId = suggestion.getCategoryCode() == null ? null
                : categories.findByCode(suggestion.getCategoryCode()).filter(Category::isActive).map(Category::getId).orElse(null);
        Priority priority = suggestion.getPriority() == null ? null : Priority.valueOf(suggestion.getPriority());
        if (categoryId == null && priority == null) {
            throw new ConflictException("Cette suggestion ne contient rien d'applicable (catégorie inconnue ou inactive)");
        }
        TicketResponse updated = ticketService.updateClassification(ticketId, new ClassificationRequest(categoryId, priority, null), admin);
        suggestion.setStatus(AiSuggestionStatus.ACCEPTED);
        return updated;
    }

    @Transactional
    public void reject(Long ticketId) {
        pending(ticketId).setStatus(AiSuggestionStatus.REJECTED);
    }

    private AiSuggestion latest(Long ticketId) {
        return suggestions.findFirstByTicketIdOrderByIdDesc(ticketId)
                .orElseThrow(() -> new NotFoundException("Aucune suggestion IA pour ce ticket"));
    }

    private AiSuggestion pending(Long ticketId) {
        AiSuggestion suggestion = latest(ticketId);
        if (suggestion.getStatus() != AiSuggestionStatus.PENDING) {
            throw new ConflictException("Cette suggestion n'est plus en attente (statut " + suggestion.getStatus() + ")");
        }
        return suggestion;
    }
}
