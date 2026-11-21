package com.smartops.interventionservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddActionRequest(
        @NotBlank(message = "La description de l'action est obligatoire") @Size(max = 1000) String description) {
}
