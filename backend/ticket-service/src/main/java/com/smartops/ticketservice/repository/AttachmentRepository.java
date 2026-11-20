package com.smartops.ticketservice.repository;

import com.smartops.ticketservice.domain.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    List<Attachment> findByTicketIdOrderByIdAsc(Long ticketId);

    Optional<Attachment> findByIdAndTicketId(Long id, Long ticketId);
}
