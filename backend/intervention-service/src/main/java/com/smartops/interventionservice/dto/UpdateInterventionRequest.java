package com.smartops.interventionservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateInterventionRequest(
        @NotBlank(message = "La description est obligatoire") @Size(max = 5000) String description,
        @Size(max = 5000) String comments) {
}
