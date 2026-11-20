package com.smartops.ticketservice.web;

import com.smartops.ticketservice.dto.CommentRequest;
import com.smartops.ticketservice.dto.CommentResponse;
import com.smartops.ticketservice.service.CommentService;
import com.smartops.ticketservice.support.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/tickets/{ticketId}/comments")
public class CommentController {

    private final CommentService service;

    public CommentController(CommentService service) {
        this.service = service;
    }

    @GetMapping
    public List<CommentResponse> list(@PathVariable Long ticketId, @AuthenticationPrincipal Jwt jwt) {
        return service.list(ticketId, CurrentUser.from(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse add(@PathVariable Long ticketId, @Valid @RequestBody CommentRequest request,
                               @AuthenticationPrincipal Jwt jwt) {
        return service.add(ticketId, request, CurrentUser.from(jwt));
    }
}
