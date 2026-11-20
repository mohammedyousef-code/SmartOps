package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.TicketAction;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ActionRequest(
        @NotNull(message = "L'action est obligatoire") TicketAction action,
        @Size(max = 1000) String reason,
        @Size(max = 5000) String resolutionDetails) {
}
