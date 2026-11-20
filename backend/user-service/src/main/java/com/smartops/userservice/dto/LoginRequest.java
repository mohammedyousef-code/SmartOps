package com.smartops.userservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "L'email est obligatoire") @Size(max = 255) String email,
        @NotBlank(message = "Le mot de passe est obligatoire") @Size(max = 128) String password) {
}
