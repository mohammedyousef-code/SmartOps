package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.Priority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTicketRequest(
        @NotBlank(message = "Le titre est obligatoire") @Size(max = 200) String title,
        @NotBlank(message = "La description est obligatoire") @Size(max = 5000) String description,
        @NotNull(message = "La catégorie est obligatoire") Long categoryId,
        Long departmentId,
        Priority priority) {
}
