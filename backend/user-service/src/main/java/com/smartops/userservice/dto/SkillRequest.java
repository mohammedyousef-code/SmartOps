package com.smartops.userservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SkillRequest(
        @NotBlank(message = "Le code est obligatoire")
        @Pattern(regexp = "^[A-Z][A-Z_]{1,49}$", message = "Code invalide : majuscules et underscores uniquement (ex. NETWORK_ADMINISTRATION)")
        String code,
        @NotBlank(message = "Le libellé est obligatoire") @Size(max = 100) String label) {
}
