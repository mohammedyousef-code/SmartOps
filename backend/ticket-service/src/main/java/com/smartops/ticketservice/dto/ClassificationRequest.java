package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.Priority;

/** Tous les champs sont optionnels : seuls ceux fournis sont modifiés. */
public record ClassificationRequest(Long categoryId, Priority priority, Long departmentId) {
}
