package com.smartops.ticketservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record EstimateRequest(
        @NotNull(message = "La durée estimée est obligatoire") @Min(1) @Max(100000) Integer minutes) {
}
