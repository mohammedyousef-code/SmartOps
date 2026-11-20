package com.smartops.ticketservice.repository;

import com.smartops.ticketservice.domain.Comment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByTicketIdOrderByIdAsc(Long ticketId);
}
