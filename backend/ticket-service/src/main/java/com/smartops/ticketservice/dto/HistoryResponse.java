package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.domain.TicketStatusHistory;

import java.time.Instant;

public record HistoryResponse(Long id, TicketStatus fromStatus, TicketStatus toStatus, Long changedBy,
                              String reason, Instant changedAt) {

    public static HistoryResponse from(TicketStatusHistory h) {
        return new HistoryResponse(h.getId(), h.getFromStatus(), h.getToStatus(), h.getChangedBy(),
                h.getReason(), h.getChangedAt());
    }
}
