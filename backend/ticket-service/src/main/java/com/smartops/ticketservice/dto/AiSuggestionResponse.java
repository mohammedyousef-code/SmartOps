package com.smartops.ticketservice.dto;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.ticketservice.domain.AiSuggestion;
import com.smartops.ticketservice.domain.AiSuggestionStatus;

import java.time.Instant;
import java.util.List;

public record AiSuggestionResponse(Long id, Long ticketId, String categoryCode, String priority, String summary,
                                   List<Long> similarTicketIds, String source, AiSuggestionStatus status, Instant createdAt) {

    public static AiSuggestionResponse from(AiSuggestion s, ObjectMapper mapper) {
        List<Long> similar;
        try {
            similar = s.getSimilarTicketIds() == null ? List.of()
                    : mapper.readValue(s.getSimilarTicketIds(), new TypeReference<List<Long>>() { });
        } catch (Exception e) {
            similar = List.of();
        }
        return new AiSuggestionResponse(s.getId(), s.getTicketId(), s.getCategoryCode(), s.getPriority(), s.getSummary(),
                similar, s.getSource(), s.getStatus(), s.getCreatedAt());
    }
}
