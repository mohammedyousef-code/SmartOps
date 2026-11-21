package com.smartops.interventionservice.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InterventionStatusTest {

    @Test
    void allowedTransitions() {
        assertThat(InterventionStatus.PLANNED.canTransitionTo(InterventionStatus.IN_PROGRESS)).isTrue();
        assertThat(InterventionStatus.PLANNED.canTransitionTo(InterventionStatus.CANCELLED)).isTrue();
        assertThat(InterventionStatus.IN_PROGRESS.canTransitionTo(InterventionStatus.COMPLETED)).isTrue();
        assertThat(InterventionStatus.IN_PROGRESS.canTransitionTo(InterventionStatus.CANCELLED)).isTrue();
    }

    @Test
    void forbiddenTransitions() {
        assertThat(InterventionStatus.PLANNED.canTransitionTo(InterventionStatus.COMPLETED)).isFalse();
        assertThat(InterventionStatus.IN_PROGRESS.canTransitionTo(InterventionStatus.PLANNED)).isFalse();
    }

    @Test
    void finalStatesHaveNoExit() {
        for (InterventionStatus target : InterventionStatus.values()) {
            assertThat(InterventionStatus.COMPLETED.canTransitionTo(target)).isFalse();
            assertThat(InterventionStatus.CANCELLED.canTransitionTo(target)).isFalse();
        }
        assertThat(InterventionStatus.COMPLETED.isFinal()).isTrue();
        assertThat(InterventionStatus.IN_PROGRESS.isFinal()).isFalse();
    }
}
