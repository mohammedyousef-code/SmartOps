package com.smartops.interventionservice.service;

import com.smartops.interventionservice.client.TicketInfo;
import com.smartops.interventionservice.client.TicketServiceClient;
import com.smartops.interventionservice.domain.Intervention;
import com.smartops.interventionservice.domain.InterventionAction;
import com.smartops.interventionservice.domain.InterventionStatus;
import com.smartops.interventionservice.dto.CompleteRequest;
import com.smartops.interventionservice.dto.CreateInterventionRequest;
import com.smartops.interventionservice.dto.InterventionResponse;
import com.smartops.interventionservice.exception.BadRequestException;
import com.smartops.interventionservice.exception.ConflictException;
import com.smartops.interventionservice.repository.InterventionActionRepository;
import com.smartops.interventionservice.repository.InterventionRepository;
import com.smartops.interventionservice.support.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InterventionServiceTest {

    private static final CurrentUser TECH = new CurrentUser(20L, "tech@x.com", "TECHNICIAN");
    private static final CurrentUser OTHER_TECH = new CurrentUser(21L, "other@x.com", "TECHNICIAN");
    private static final CurrentUser ADMIN = new CurrentUser(1L, "admin@x.com", "ADMIN");
    private static final CurrentUser MANAGER = new CurrentUser(3L, "manager@x.com", "MANAGER");

    @Mock
    InterventionRepository interventions;
    @Mock
    InterventionActionRepository actions;
    @Mock
    TicketServiceClient ticketClient;
    @Mock
    OutboxService outbox;

    InterventionService service;

    @BeforeEach
    void setUp() {
        TransactionTemplate transaction = new TransactionTemplate(mock(PlatformTransactionManager.class));
        service = new InterventionService(interventions, actions, ticketClient, outbox, transaction);
    }

    private Intervention intervention(InterventionStatus status) {
        Intervention i = new Intervention(42L, "TCK-2026-000042", TECH.id(), TECH.email(), "Remplacer la borne Wi-Fi");
        ReflectionTestUtils.setField(i, "id", 7L);
        i.setStatus(status);
        when(interventions.findById(7L)).thenReturn(Optional.of(i));
        return i;
    }

    private static TicketInfo ticket(Long assignedTo, String status) {
        return new TicketInfo(42L, "TCK-2026-000042", "Wi-Fi HS", status, assignedTo, 10L);
    }

    @Test
    void createRequiresTicketAssignedToTheCaller() {
        when(ticketClient.getTicket(42L, "jwt")).thenReturn(ticket(99L, "IN_PROGRESS"));

        assertThatThrownBy(() -> service.create(new CreateInterventionRequest(42L, "Diagnostic"), TECH, "jwt"))
                .isInstanceOf(AccessDeniedException.class);
        verify(interventions, never()).save(any(Intervention.class));
    }

    @Test
    void createRejectsTicketsThatAreNotWorkable() {
        when(ticketClient.getTicket(42L, "jwt")).thenReturn(ticket(TECH.id(), "OPEN"));

        assertThatThrownBy(() -> service.create(new CreateInterventionRequest(42L, "Diagnostic"), TECH, "jwt"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void createStoresAPlannedInterventionForTheAssignedTechnician() {
        when(ticketClient.getTicket(42L, "jwt")).thenReturn(ticket(TECH.id(), "IN_PROGRESS"));
        when(interventions.save(any(Intervention.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InterventionResponse response = service.create(new CreateInterventionRequest(42L, "Diagnostic"), TECH, "jwt");

        assertThat(response.status()).isEqualTo(InterventionStatus.PLANNED);
        assertThat(response.ticketId()).isEqualTo(42L);
        assertThat(response.technicianId()).isEqualTo(TECH.id());
    }

    @Test
    void startMovesToInProgressAndPublishesStartedEvent() {
        Intervention i = intervention(InterventionStatus.PLANNED);

        InterventionResponse response = service.start(7L, TECH);

        assertThat(response.status()).isEqualTo(InterventionStatus.IN_PROGRESS);
        assertThat(i.getStartedAt()).isNotNull();
        verify(outbox).record(eq("InterventionStarted"), eq("intervention.started"), eq(7L), anyMap());
    }

    @Test
    void anotherTechnicianCannotStart() {
        intervention(InterventionStatus.PLANNED);

        assertThatThrownBy(() -> service.start(7L, OTHER_TECH)).isInstanceOf(AccessDeniedException.class);
        verify(outbox, never()).record(any(), any(), any(), anyMap());
    }

    @Test
    void actionsAreOnlyAcceptedWhileInProgress() {
        intervention(InterventionStatus.PLANNED);

        assertThatThrownBy(() -> service.addAction(7L, "Redémarrage de la borne", TECH))
                .isInstanceOf(ConflictException.class);
        verify(actions, never()).save(any(InterventionAction.class));
    }

    @Test
    void actionIsRecordedDuringTheIntervention() {
        intervention(InterventionStatus.IN_PROGRESS);

        service.addAction(7L, "Redémarrage de la borne", TECH);

        verify(actions).save(any(InterventionAction.class));
    }

    @Test
    void completeStoresReportAndPublishesCompletedEvent() {
        Intervention i = intervention(InterventionStatus.IN_PROGRESS);
        i.setStartedAt(java.time.Instant.now().minusSeconds(600));

        InterventionResponse response = service.complete(7L, new CompleteRequest("Borne remplacée", null), TECH);

        assertThat(response.status()).isEqualTo(InterventionStatus.COMPLETED);
        assertThat(i.getEndedAt()).isNotNull();
        assertThat(i.getResolutionReport()).isEqualTo("Borne remplacée");
        assertThat(response.durationMinutes()).isGreaterThanOrEqualTo(9L);
        verify(outbox).record(eq("InterventionCompleted"), eq("intervention.completed"), eq(7L), anyMap());
    }

    @Test
    void cannotCompleteAPlannedIntervention() {
        intervention(InterventionStatus.PLANNED);

        assertThatThrownBy(() -> service.complete(7L, new CompleteRequest("rapport", null), TECH))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void completedInterventionCannotBeCancelledOrEdited() {
        intervention(InterventionStatus.COMPLETED);

        assertThatThrownBy(() -> service.cancel(7L, "erreur", TECH)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.update(7L,
                new com.smartops.interventionservice.dto.UpdateInterventionRequest("autre", null), TECH))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void adminCanCancelAnInProgressIntervention() {
        Intervention i = intervention(InterventionStatus.IN_PROGRESS);

        service.cancel(7L, "Technicien indisponible", ADMIN);

        assertThat(i.getStatus()).isEqualTo(InterventionStatus.CANCELLED);
        assertThat(i.getComments()).contains("Technicien indisponible");
        verify(outbox).record(eq("InterventionCancelled"), eq("intervention.cancelled"), eq(7L), anyMap());
    }

    @Test
    void ownerAndStaffCanViewButOtherTechniciansCannot() {
        intervention(InterventionStatus.PLANNED);

        assertThat(service.get(7L, TECH).id()).isEqualTo(7L);
        assertThat(service.get(7L, MANAGER).id()).isEqualTo(7L);
        assertThatThrownBy(() -> service.get(7L, OTHER_TECH)).isInstanceOf(AccessDeniedException.class);
    }
}
