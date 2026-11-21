package com.smartops.interventionservice.dto;

import com.smartops.interventionservice.domain.Intervention;
import com.smartops.interventionservice.domain.InterventionAction;
import com.smartops.interventionservice.domain.InterventionStatus;

import java.time.Instant;
import java.util.List;

/** {@code actions} est null dans les listes (résumé) et renseigné dans le détail. */
public record InterventionResponse(Long id, Long ticketId, String ticketReference, Long technicianId,
                                   String technicianEmail, String description, InterventionStatus status,
                                   Instant startedAt, Instant endedAt, Long durationMinutes,
                                   String resolutionReport, String comments, List<ActionResponse> actions,
                                   Instant createdAt, Instant updatedAt) {

    public static InterventionResponse summary(Intervention i) {
        return build(i, null);
    }

    public static InterventionResponse detail(Intervention i, List<InterventionAction> actions) {
        return build(i, actions.stream().map(ActionResponse::from).toList());
    }

    private static InterventionResponse build(Intervention i, List<ActionResponse> actions) {
        return new InterventionResponse(i.getId(), i.getTicketId(), i.getTicketReference(), i.getTechnicianId(),
                i.getTechnicianEmail(), i.getDescription(), i.getStatus(), i.getStartedAt(), i.getEndedAt(),
                i.durationMinutes(), i.getResolutionReport(), i.getComments(), actions,
                i.getCreatedAt(), i.getUpdatedAt());
    }
}
