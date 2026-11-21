package com.smartops.interventionservice.dto;

import com.smartops.interventionservice.domain.InterventionAction;

import java.time.Instant;

public record ActionResponse(Long id, String description, Long performedBy, Instant performedAt) {

    public static ActionResponse from(InterventionAction a) {
        return new ActionResponse(a.getId(), a.getDescription(), a.getPerformedBy(), a.getPerformedAt());
    }
}
