package com.smartops.userservice.dto;

import jakarta.validation.constraints.NotNull;

public record SetActiveRequest(@NotNull(message = "Le champ active est obligatoire") Boolean active) {
}
