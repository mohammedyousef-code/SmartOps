package com.smartops.userservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PasswordResetConfirmRequest(
        @NotBlank(message = "Le jeton est obligatoire") String token,
        @NotBlank(message = "Le nouveau mot de passe est obligatoire")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{10,128}$",
                message = "Le mot de passe doit contenir 10 caractères minimum, dont une lettre et un chiffre")
        String newPassword) {
}
