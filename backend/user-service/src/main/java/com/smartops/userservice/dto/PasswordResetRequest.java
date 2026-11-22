package com.smartops.userservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetRequest(
        @NotBlank(message = "L'email est obligatoire") @Email(message = "Email invalide") @Size(max = 255) String email) {
}
