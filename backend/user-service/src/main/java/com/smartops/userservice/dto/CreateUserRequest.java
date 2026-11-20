package com.smartops.userservice.dto;

import com.smartops.userservice.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank(message = "L'email est obligatoire") @Email(message = "Email invalide") @Size(max = 255) String email,
        @NotBlank(message = "Le prénom est obligatoire") @Size(max = 100) String firstName,
        @NotBlank(message = "Le nom est obligatoire") @Size(max = 100) String lastName,
        @NotNull(message = "Le rôle est obligatoire") Role role,
        Long departmentId,
        @NotBlank(message = "Le mot de passe est obligatoire")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{10,128}$",
                message = "Le mot de passe doit contenir 10 caractères minimum, dont une lettre et un chiffre")
        String password) {
}
