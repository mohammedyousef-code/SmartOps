package com.smartops.userservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank(message = "Le prénom est obligatoire") @Size(max = 100) String firstName,
        @NotBlank(message = "Le nom est obligatoire") @Size(max = 100) String lastName) {
}
