package com.smartops.interventionservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelRequest(@NotBlank(message = "Le motif est obligatoire") @Size(max = 1000) String reason) {
}
