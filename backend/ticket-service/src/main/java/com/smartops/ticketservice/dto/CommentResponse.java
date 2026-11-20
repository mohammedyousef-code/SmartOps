package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.Comment;

import java.time.Instant;

public record CommentResponse(Long id, Long ticketId, Long authorId, String authorEmail, String content,
                              Instant createdAt) {

    public static CommentResponse from(Comment c) {
        return new CommentResponse(c.getId(), c.getTicketId(), c.getAuthorId(), c.getAuthorEmail(),
                c.getContent(), c.getCreatedAt());
    }
}
