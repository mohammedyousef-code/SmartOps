package com.smartops.ticketservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.ticketservice.domain.AiSuggestion;
import com.smartops.ticketservice.domain.AiSuggestionStatus;
import com.smartops.ticketservice.domain.Category;
import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.dto.AiSuggestionResponse;
import com.smartops.ticketservice.dto.ClassificationRequest;
import com.smartops.ticketservice.exception.ConflictException;
import com.smartops.ticketservice.exception.NotFoundException;
import com.smartops.ticketservice.repository.AiSuggestionRepository;
import com.smartops.ticketservice.repository.CategoryRepository;
import com.smartops.ticketservice.support.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiSuggestionServiceTest {

    private static final CurrentUser ADMIN = new CurrentUser(1L, "admin@x.com", "ADMIN");
    private static final CurrentUser TECH = new CurrentUser(20L, "tech@x.com", "TECHNICIAN");
    private static final CurrentUser OTHER_TECH = new CurrentUser(21L, "other@x.com", "TECHNICIAN");
    private static final CurrentUser EMPLOYEE = new CurrentUser(10L, "emp@x.com", "EMPLOYEE");

    @Mock
    AiSuggestionRepository suggestions;
    @Mock
    TicketService ticketService;
    @Mock
    CategoryRepository categories;

    AiSuggestionService service;

    @BeforeEach
    void setUp() {
        service = new AiSuggestionService(suggestions, ticketService, categories, new ObjectMapper());
    }

    private AiSuggestion suggestion(AiSuggestionStatus status, String category, String priority) {
        return new AiSuggestion(42L, category, priority, "Résumé", "[7,9]", "LLM", status, Instant.now());
    }

    private Ticket ticket() {
        Ticket t = new Ticket("Wi-Fi HS", "desc", new Category("OTHER", "Autres", null), 1L, Priority.MEDIUM, 10L, "emp@x.com");
        t.setStatus(TicketStatus.ASSIGNED);
        t.setAssignedTo(TECH.id());
        return t;
    }

    @Test
    void staffAndTheAssignedTechnicianCanReadTheSuggestionButNotTheRequesterNorOtherTechnicians() {
        when(ticketService.findEntity(42L)).thenReturn(ticket());
        when(suggestions.findFirstByTicketIdOrderByIdDesc(42L)).thenReturn(Optional.of(suggestion(AiSuggestionStatus.PENDING, "NETWORK", "HIGH")));

        AiSuggestionResponse response = service.get(42L, TECH);
        assertThat(response.categoryCode()).isEqualTo("NETWORK");
        assertThat(response.similarTicketIds()).containsExactly(7L, 9L);
        assertThat(service.get(42L, ADMIN).status()).isEqualTo(AiSuggestionStatus.PENDING);

        assertThatThrownBy(() -> service.get(42L, EMPLOYEE)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.get(42L, OTHER_TECH)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void missingSuggestionIsNotFound() {
        when(ticketService.findEntity(42L)).thenReturn(ticket());
        when(suggestions.findFirstByTicketIdOrderByIdDesc(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(42L, ADMIN)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void acceptingAppliesCategoryAndPriorityThroughTheNormalClassificationPath() {
        AiSuggestion pending = suggestion(AiSuggestionStatus.PENDING, "NETWORK", "HIGH");
        Category network = new Category("NETWORK", "Problèmes réseau", "NETWORK_ADMINISTRATION");
        ReflectionTestUtils.setField(network, "id", 5L);
        when(suggestions.findFirstByTicketIdOrderByIdDesc(42L)).thenReturn(Optional.of(pending));
        when(categories.findByCode("NETWORK")).thenReturn(Optional.of(network));

        service.accept(42L, ADMIN);

        ArgumentCaptor<ClassificationRequest> request = ArgumentCaptor.forClass(ClassificationRequest.class);
        verify(ticketService).updateClassification(eq(42L), request.capture(), eq(ADMIN));
        assertThat(request.getValue().categoryId()).isEqualTo(5L);
        assertThat(request.getValue().priority()).isEqualTo(Priority.HIGH);
        assertThat(pending.getStatus()).isEqualTo(AiSuggestionStatus.ACCEPTED);
    }

    @Test
    void anInactiveCategoryIsNotAppliedButThePriorityStillIs() {
        AiSuggestion pending = suggestion(AiSuggestionStatus.PENDING, "NETWORK", "CRITICAL");
        Category inactive = new Category("NETWORK", "Problèmes réseau", null);
        inactive.setActive(false);
        when(suggestions.findFirstByTicketIdOrderByIdDesc(42L)).thenReturn(Optional.of(pending));
        when(categories.findByCode("NETWORK")).thenReturn(Optional.of(inactive));

        service.accept(42L, ADMIN);

        ArgumentCaptor<ClassificationRequest> request = ArgumentCaptor.forClass(ClassificationRequest.class);
        verify(ticketService).updateClassification(eq(42L), request.capture(), eq(ADMIN));
        assertThat(request.getValue().categoryId()).isNull();
        assertThat(request.getValue().priority()).isEqualTo(Priority.CRITICAL);
    }

    @Test
    void aSuggestionWithNothingApplicableIsRefused() {
        when(suggestions.findFirstByTicketIdOrderByIdDesc(42L)).thenReturn(Optional.of(suggestion(AiSuggestionStatus.PENDING, "INCONNUE", null)));
        when(categories.findByCode("INCONNUE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.accept(42L, ADMIN)).isInstanceOf(ConflictException.class);
        verify(ticketService, never()).updateClassification(any(), any(), any());
    }

    @Test
    void onlyPendingSuggestionsCanBeAcceptedOrRejected() {
        when(suggestions.findFirstByTicketIdOrderByIdDesc(42L)).thenReturn(Optional.of(suggestion(AiSuggestionStatus.ACCEPTED, "NETWORK", "HIGH")));

        assertThatThrownBy(() -> service.accept(42L, ADMIN)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.reject(42L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectingMarksTheSuggestionRejectedWithoutTouchingTheTicket() {
        AiSuggestion pending = suggestion(AiSuggestionStatus.PENDING, "NETWORK", "HIGH");
        when(suggestions.findFirstByTicketIdOrderByIdDesc(42L)).thenReturn(Optional.of(pending));

        service.reject(42L);

        assertThat(pending.getStatus()).isEqualTo(AiSuggestionStatus.REJECTED);
        verify(ticketService, never()).updateClassification(any(), any(), any());
    }
}
