package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.TicketStatus;

public record TicketFilter(TicketStatus status, Priority priority, Long categoryId, Long departmentId,
                           Long assignedTo, Long createdBy, String q) {
}
