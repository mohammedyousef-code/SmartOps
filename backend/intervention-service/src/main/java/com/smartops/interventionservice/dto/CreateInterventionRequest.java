package com.smartops.interventionservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateInterventionRequest(
        @NotNull(message = "Le ticket est obligatoire") Long ticketId,
        @NotBlank(message = "La description est obligatoire") @Size(max = 5000) String description) {
}
