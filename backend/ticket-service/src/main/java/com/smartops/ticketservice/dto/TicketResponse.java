package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.domain.TicketStatus;

import java.time.Instant;

public record TicketResponse(Long id, String reference, String title, String description, CategoryResponse category,
                             Long departmentId, Priority priority, TicketStatus status, Long createdBy,
                             String createdByEmail, Long assignedTo, Integer estimatedResolutionMinutes,
                             String resolutionDetails, Instant slaResponseDue, Instant slaResolutionDue,
                             boolean slaPaused, boolean slaBreached, Instant firstResponseAt, Instant resolvedAt,
                             Instant closedAt, int reopenCount, Instant createdAt, Instant updatedAt) {

    public static TicketResponse from(Ticket t) {
        return new TicketResponse(t.getId(), t.getReference(), t.getTitle(), t.getDescription(),
                CategoryResponse.from(t.getCategory()), t.getDepartmentId(), t.getPriority(), t.getStatus(),
                t.getCreatedBy(), t.getCreatedByEmail(), t.getAssignedTo(), t.getEstimatedResolutionMinutes(),
                t.getResolutionDetails(), t.getSlaResponseDue(), t.getSlaResolutionDue(),
                t.getSlaPausedAt() != null, t.isSlaBreached(), t.getFirstResponseAt(), t.getResolvedAt(),
                t.getClosedAt(), t.getReopenCount(), t.getCreatedAt(), t.getUpdatedAt());
    }
}
