package com.smartops.ticketservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @NotBlank(message = "Le code est obligatoire")
        @Pattern(regexp = "^[A-Z][A-Z_]{1,49}$", message = "Code invalide : majuscules et underscores uniquement")
        String code,
        @NotBlank(message = "Le nom est obligatoire") @Size(max = 100) String name,
        @Pattern(regexp = "^[A-Z][A-Z_]{1,49}$", message = "Code de compétence invalide") String requiredSkillCode,
        Boolean active) {
}
