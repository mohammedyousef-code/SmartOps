package com.smartops.ticketservice.dto;

import jakarta.validation.constraints.NotNull;

public record AssignRequest(@NotNull(message = "Le technicien est obligatoire") Long technicianId) {
}
