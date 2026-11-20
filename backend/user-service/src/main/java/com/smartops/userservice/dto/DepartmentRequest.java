package com.smartops.userservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DepartmentRequest(
        @NotBlank(message = "Le nom est obligatoire") @Size(max = 100) String name,
        @Size(max = 500) String description) {
}
