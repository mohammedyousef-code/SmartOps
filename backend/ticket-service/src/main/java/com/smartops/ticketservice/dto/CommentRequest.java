package com.smartops.ticketservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentRequest(@NotBlank(message = "Le commentaire est vide") @Size(max = 5000) String content) {
}
