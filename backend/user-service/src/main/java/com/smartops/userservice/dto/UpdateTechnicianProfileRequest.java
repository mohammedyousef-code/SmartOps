package com.smartops.userservice.dto;

import com.smartops.userservice.domain.Availability;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

public record UpdateTechnicianProfileRequest(
        @NotNull(message = "La disponibilité est obligatoire") Availability availability,
        @NotNull(message = "La charge maximale est obligatoire") @Min(1) @Max(50) Integer maxConcurrentTickets,
        @NotNull(message = "La liste des compétences est obligatoire") Set<@NotBlank String> skillCodes) {
}
