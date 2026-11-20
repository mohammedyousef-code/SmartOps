package com.smartops.ticketservice.service;

import com.smartops.ticketservice.domain.Comment;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.dto.CommentRequest;
import com.smartops.ticketservice.dto.CommentResponse;
import com.smartops.ticketservice.exception.ConflictException;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.repository.CommentRepository;
import com.smartops.ticketservice.support.CurrentUser;
import com.smartops.ticketservice.support.Events;
import com.smartops.ticketservice.support.TicketAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class CommentService {

    private final CommentRepository comments;
    private final TicketService ticketService;
    private final OutboxService outbox;

    public CommentService(CommentRepository comments, TicketService ticketService, OutboxService outbox) {
        this.comments = comments;
        this.ticketService = ticketService;
        this.outbox = outbox;
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> list(Long ticketId, CurrentUser user) {
        Ticket ticket = ticketService.findEntity(ticketId);
        TicketAccess.assertCanView(ticket, user);
        return comments.findByTicketIdOrderByIdAsc(ticketId).stream().map(CommentResponse::from).toList();
    }

    @Transactional
    public CommentResponse add(Long ticketId, CommentRequest request, CurrentUser user) {
        Ticket ticket = ticketService.findEntity(ticketId);
        TicketAccess.assertCanContribute(ticket, user);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("Les commentaires sont fermés sur un ticket clos");
        }
        Comment comment = comments.save(new Comment(ticketId, user.id(), user.email(),
                request.content().trim(), Instant.now()));

        Map<String, Object> data = Events.base(ticket);
        data.put("commentId", comment.getId());
        data.put("authorId", user.id());
        data.put("authorEmail", user.email());
        outbox.record("CommentAdded", "ticket.commented", ticketId, data);
        return CommentResponse.from(comment);
    }
}
