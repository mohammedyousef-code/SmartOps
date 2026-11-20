package com.smartops.ticketservice.service;

import com.smartops.ticketservice.domain.Category;
import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketAction;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.domain.TicketStatusHistory;
import com.smartops.ticketservice.dto.ActionRequest;
import com.smartops.ticketservice.dto.TicketResponse;
import com.smartops.ticketservice.exception.BadRequestException;
import com.smartops.ticketservice.exception.ConflictException;
import com.smartops.ticketservice.repository.AssignmentRejectionRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import com.smartops.ticketservice.repository.TicketStatusHistoryRepository;
import com.smartops.ticketservice.support.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketWorkflowServiceTest {

    private static final CurrentUser CREATOR = new CurrentUser(10L, "emp@x.com", "EMPLOYEE");
    private static final CurrentUser TECHNICIAN = new CurrentUser(20L, "tech@x.com", "TECHNICIAN");
    private static final CurrentUser OTHER_TECHNICIAN = new CurrentUser(21L, "other@x.com", "TECHNICIAN");
    private static final CurrentUser ADMIN = new CurrentUser(1L, "admin@x.com", "ADMIN");

    @Mock
    TicketRepository tickets;
    @Mock
    TicketStatusHistoryRepository history;
    @Mock
    AssignmentRejectionRepository rejections;
    @Mock
    OutboxService outbox;
    @Mock
    SlaService sla;

    TicketWorkflowService service;

    @BeforeEach
    void setUp() {
        service = new TicketWorkflowService(tickets, history, rejections, outbox, sla);
    }

    private Ticket ticket(TicketStatus status) {
        Ticket t = new Ticket("Wi-Fi HS", "Plus de connexion", new Category("NETWORK", "Réseau", null),
                1L, Priority.HIGH, CREATOR.id(), CREATOR.email());
        ReflectionTestUtils.setField(t, "id", 42L);
        t.setReference("TCK-2026-000042");
        t.setAssignedTo(TECHNICIAN.id());
        t.setStatus(status);
        when(tickets.findById(42L)).thenReturn(Optional.of(t));
        return t;
    }

    private static ActionRequest action(TicketAction action, String reason, String details) {
        return new ActionRequest(action, reason, details);
    }

    @Test
    void assigneeAcceptsAndFirstResponseIsRecorded() {
        Ticket t = ticket(TicketStatus.ASSIGNED);

        TicketResponse response = service.performAction(42L, action(TicketAction.ACCEPT, null, null), TECHNICIAN);

        assertThat(response.status()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(t.getFirstResponseAt()).isNotNull();
        verify(history).save(any(TicketStatusHistory.class));
        verify(outbox).record(eq("TicketUpdated"), eq("ticket.updated"), eq(42L), anyMap());
    }

    @Test
    void anotherTechnicianCannotAccept() {
        ticket(TicketStatus.ASSIGNED);

        assertThatThrownBy(() -> service.performAction(42L, action(TicketAction.ACCEPT, null, null), OTHER_TECHNICIAN))
                .isInstanceOf(AccessDeniedException.class);
        verify(outbox, never()).record(any(), any(), any(), anyMap());
    }

    @Test
    void creatorCanViewButCannotAccept() {
        ticket(TicketStatus.ASSIGNED);

        assertThatThrownBy(() -> service.performAction(42L, action(TicketAction.ACCEPT, null, null), CREATOR))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectRequiresReasonThenUnassignsTicket() {
        Ticket t = ticket(TicketStatus.ASSIGNED);

        assertThatThrownBy(() -> service.performAction(42L, action(TicketAction.REJECT, " ", null), TECHNICIAN))
                .isInstanceOf(BadRequestException.class);

        service.performAction(42L, action(TicketAction.REJECT, "Hors de mes compétences", null), TECHNICIAN);

        assertThat(t.getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(t.getAssignedTo()).isNull();
        verify(rejections).save(any());
    }

    @Test
    void resolveRequiresDetailsAndPublishesResolvedEvent() {
        Ticket t = ticket(TicketStatus.IN_PROGRESS);

        assertThatThrownBy(() -> service.performAction(42L, action(TicketAction.RESOLVE, null, null), TECHNICIAN))
                .isInstanceOf(BadRequestException.class);

        service.performAction(42L, action(TicketAction.RESOLVE, null, "Câble remplacé"), TECHNICIAN);

        assertThat(t.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(t.getResolvedAt()).isNotNull();
        assertThat(t.getResolutionDetails()).isEqualTo("Câble remplacé");
        verify(outbox).record(eq("TicketResolved"), eq("ticket.resolved"), eq(42L), anyMap());
    }

    @Test
    void cannotResolveATicketThatIsNotInProgress() {
        ticket(TicketStatus.ASSIGNED);

        assertThatThrownBy(() -> service.performAction(42L, action(TicketAction.RESOLVE, null, "ok"), TECHNICIAN))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void holdPausesSlaAndResumeRestartsIt() {
        Ticket t = ticket(TicketStatus.IN_PROGRESS);

        service.performAction(42L, action(TicketAction.HOLD, "Attente de la pièce", null), TECHNICIAN);
        assertThat(t.getStatus()).isEqualTo(TicketStatus.PENDING);
        verify(sla).pause(eq(t), any(Instant.class));

        service.performAction(42L, action(TicketAction.RESUME, null, null), TECHNICIAN);
        assertThat(t.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        verify(sla).resume(eq(t), any(Instant.class));
    }

    @Test
    void onlyCreatorCanReopenAndSlaRestarts() {
        Ticket t = ticket(TicketStatus.RESOLVED);
        t.setResolvedAt(Instant.now());

        assertThatThrownBy(() -> service.performAction(42L, action(TicketAction.REOPEN, "Toujours en panne", null), TECHNICIAN))
                .isInstanceOf(AccessDeniedException.class);

        service.performAction(42L, action(TicketAction.REOPEN, "Toujours en panne", null), CREATOR);

        assertThat(t.getStatus()).isEqualTo(TicketStatus.REOPENED);
        assertThat(t.getReopenCount()).isEqualTo(1);
        assertThat(t.getResolvedAt()).isNull();
        verify(sla).start(eq(t), any(Instant.class));
    }

    @Test
    void creatorConfirmsResolutionAndTicketIsClosed() {
        Ticket t = ticket(TicketStatus.RESOLVED);

        service.performAction(42L, action(TicketAction.CONFIRM, null, null), CREATOR);

        assertThat(t.getStatus()).isEqualTo(TicketStatus.CLOSED);
        assertThat(t.getClosedAt()).isNotNull();
    }

    @Test
    void creatorOrAdminCanCancelAnOpenTicketButNotAnAssignedOne() {
        Ticket open = ticket(TicketStatus.OPEN);
        service.performAction(42L, action(TicketAction.CANCEL, null, null), ADMIN);
        assertThat(open.getStatus()).isEqualTo(TicketStatus.CLOSED);

        Ticket assigned = ticket(TicketStatus.ASSIGNED);
        assertThatThrownBy(() -> service.performAction(42L, action(TicketAction.CANCEL, null, null), CREATOR))
                .isInstanceOf(ConflictException.class);
        assertThat(assigned.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
    }
}
