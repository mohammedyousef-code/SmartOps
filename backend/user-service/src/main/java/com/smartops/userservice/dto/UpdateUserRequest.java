package com.smartops.userservice.dto;

import com.smartops.userservice.domain.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @NotBlank(message = "Le prénom est obligatoire") @Size(max = 100) String firstName,
        @NotBlank(message = "Le nom est obligatoire") @Size(max = 100) String lastName,
        @NotNull(message = "Le rôle est obligatoire") Role role,
        Long departmentId) {
}
