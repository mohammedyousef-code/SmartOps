package com.smartops.ticketservice.web;

import com.smartops.ticketservice.dto.AiSuggestionResponse;
import com.smartops.ticketservice.dto.TicketResponse;
import com.smartops.ticketservice.service.AiSuggestionService;
import com.smartops.ticketservice.support.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tickets/{ticketId}/ai-suggestion")
public class AiSuggestionController {

    private final AiSuggestionService service;

    public AiSuggestionController(AiSuggestionService service) {
        this.service = service;
    }

    @GetMapping
    public AiSuggestionResponse get(@PathVariable Long ticketId, @AuthenticationPrincipal Jwt jwt) {
        return service.get(ticketId, CurrentUser.from(jwt));
    }

    @PostMapping("/accept")
    @PreAuthorize("hasRole('ADMIN')")
    public TicketResponse accept(@PathVariable Long ticketId, @AuthenticationPrincipal Jwt jwt) {
        return service.accept(ticketId, CurrentUser.from(jwt));
    }

    @PostMapping("/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void reject(@PathVariable Long ticketId) {
        service.reject(ticketId);
    }
}
