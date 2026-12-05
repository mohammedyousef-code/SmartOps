package com.smartops.ticketservice.repository;

import com.smartops.ticketservice.domain.AiSuggestion;
import com.smartops.ticketservice.domain.AiSuggestionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AiSuggestionRepository extends JpaRepository<AiSuggestion, Long> {

    Optional<AiSuggestion> findFirstByTicketIdOrderByIdDesc(Long ticketId);

    List<AiSuggestion> findByTicketIdAndStatus(Long ticketId, AiSuggestionStatus status);
}
