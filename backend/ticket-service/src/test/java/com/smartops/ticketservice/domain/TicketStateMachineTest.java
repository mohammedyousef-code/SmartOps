package com.smartops.ticketservice.domain;

import com.smartops.ticketservice.exception.ConflictException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketStateMachineTest {

    @Test
    void nominalLifecycleIsAllowed() {
        assertThat(TicketStateMachine.canTransition(TicketStatus.OPEN, TicketStatus.ASSIGNED)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.IN_PROGRESS, TicketStatus.PENDING)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.PENDING, TicketStatus.IN_PROGRESS)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.RESOLVED, TicketStatus.CLOSED)).isTrue();
    }

    @Test
    void reopenAndRejectPathsAreAllowed() {
        assertThat(TicketStateMachine.canTransition(TicketStatus.RESOLVED, TicketStatus.REOPENED)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.REOPENED, TicketStatus.ASSIGNED)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.REOPENED, TicketStatus.IN_PROGRESS)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.ASSIGNED, TicketStatus.OPEN)).isTrue();
        assertThat(TicketStateMachine.canTransition(TicketStatus.OPEN, TicketStatus.CLOSED)).isTrue();
    }

    @Test
    void shortcutsAreForbidden() {
        assertThat(TicketStateMachine.canTransition(TicketStatus.OPEN, TicketStatus.RESOLVED)).isFalse();
        assertThat(TicketStateMachine.canTransition(TicketStatus.OPEN, TicketStatus.IN_PROGRESS)).isFalse();
        assertThat(TicketStateMachine.canTransition(TicketStatus.ASSIGNED, TicketStatus.RESOLVED)).isFalse();
        assertThat(TicketStateMachine.canTransition(TicketStatus.RESOLVED, TicketStatus.IN_PROGRESS)).isFalse();
        assertThat(TicketStateMachine.canTransition(TicketStatus.PENDING, TicketStatus.RESOLVED)).isFalse();
    }

    @Test
    void closedIsTerminal() {
        for (TicketStatus target : TicketStatus.values()) {
            assertThat(TicketStateMachine.canTransition(TicketStatus.CLOSED, target)).isFalse();
        }
        assertThat(TicketStateMachine.allowedFrom(TicketStatus.CLOSED)).isEmpty();
    }

    @Test
    void assertTransitionThrowsConflictOnForbiddenTransition() {
        assertThatThrownBy(() -> TicketStateMachine.assertTransition(TicketStatus.OPEN, TicketStatus.RESOLVED))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("OPEN")
                .hasMessageContaining("RESOLVED");
        assertThatCode(() -> TicketStateMachine.assertTransition(TicketStatus.OPEN, TicketStatus.ASSIGNED))
                .doesNotThrowAnyException();
    }
}
