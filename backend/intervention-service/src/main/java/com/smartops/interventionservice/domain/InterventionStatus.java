package com.smartops.interventionservice.domain;

public enum InterventionStatus {
    PLANNED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED;

    /** PLANNED -> IN_PROGRESS | CANCELLED ; IN_PROGRESS -> COMPLETED | CANCELLED ; états finaux : aucune sortie. */
    public boolean canTransitionTo(InterventionStatus target) {
        return switch (this) {
            case PLANNED -> target == IN_PROGRESS || target == CANCELLED;
            case IN_PROGRESS -> target == COMPLETED || target == CANCELLED;
            case COMPLETED, CANCELLED -> false;
        };
    }

    public boolean isFinal() {
        return this == COMPLETED || this == CANCELLED;
    }
}
