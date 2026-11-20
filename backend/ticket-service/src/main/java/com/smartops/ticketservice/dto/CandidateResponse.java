package com.smartops.ticketservice.dto;

import java.util.List;

/** Technicien candidat à l'assignation. Suggestion uniquement : l'administrateur décide. */
public record CandidateResponse(Long technicianId, String email, String firstName, String lastName,
                                String availability, long activeTickets, int maxConcurrentTickets, int score,
                                boolean matchesRequiredSkill, List<String> reasons) {
}
