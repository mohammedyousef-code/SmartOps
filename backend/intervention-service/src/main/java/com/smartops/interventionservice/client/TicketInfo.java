package com.smartops.interventionservice.client;

/** Extrait d'un ticket tel que renvoyé par le ticket-service (les autres champs sont ignorés). */
public record TicketInfo(Long id, String reference, String title, String status, Long assignedTo, Long createdBy) {
}
