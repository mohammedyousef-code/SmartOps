package com.smartops.userservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ChangePasswordRequest(
        @NotBlank(message = "Le mot de passe actuel est obligatoire") String currentPassword,
        @NotBlank(message = "Le nouveau mot de passe est obligatoire")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{10,128}$",
                message = "Le mot de passe doit contenir 10 caractères minimum, dont une lettre et un chiffre")
        String newPassword) {
}
