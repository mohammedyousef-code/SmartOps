package com.smartops.interventionservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompleteRequest(
        @NotBlank(message = "Le rapport de résolution est obligatoire") @Size(max = 5000) String resolutionReport,
        @Size(max = 5000) String comments) {
}
