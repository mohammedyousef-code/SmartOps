package com.smartops.ticketservice.service;

import com.smartops.ticketservice.config.AppProperties;
import com.smartops.ticketservice.domain.Attachment;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.dto.AttachmentResponse;
import com.smartops.ticketservice.exception.BadRequestException;
import com.smartops.ticketservice.exception.NotFoundException;
import com.smartops.ticketservice.repository.AttachmentRepository;
import com.smartops.ticketservice.storage.FileValidator;
import com.smartops.ticketservice.storage.StorageService;
import com.smartops.ticketservice.support.CurrentUser;
import com.smartops.ticketservice.support.TicketAccess;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.List;

@Service
public class AttachmentService {

    public record Download(Attachment metadata, Resource resource) {
    }

    private final AttachmentRepository attachments;
    private final TicketService ticketService;
    private final StorageService storage;
    private final AppProperties properties;

    public AttachmentService(AttachmentRepository attachments, TicketService ticketService,
                             StorageService storage, AppProperties properties) {
        this.attachments = attachments;
        this.ticketService = ticketService;
        this.storage = storage;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> list(Long ticketId, CurrentUser user) {
        Ticket ticket = ticketService.findEntity(ticketId);
        TicketAccess.assertCanView(ticket, user);
        return attachments.findByTicketIdOrderByIdAsc(ticketId).stream().map(AttachmentResponse::from).toList();
    }

    @Transactional
    public AttachmentResponse upload(Long ticketId, MultipartFile file, CurrentUser user) {
        Ticket ticket = ticketService.findEntity(ticketId);
        TicketAccess.assertCanContribute(ticket, user);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Aucun fichier reçu");
        }
        try {
            byte[] head;
            try (InputStream in = file.getInputStream()) {
                head = in.readNBytes(16);
            }
            FileValidator.Validated validated = FileValidator.validate(file.getOriginalFilename(), head,
                    file.getSize(), properties.storage().maxFileSizeBytes());
            String key;
            try (InputStream in = file.getInputStream()) {
                key = storage.store(ticketId, in);
            }
            Attachment saved = attachments.save(new Attachment(ticketId, validated.safeName(),
                    validated.contentType(), file.getSize(), key, user.id(), Instant.now()));
            return AttachmentResponse.from(saved);
        } catch (IOException e) {
            throw new UncheckedIOException("Lecture du fichier impossible", e);
        }
    }

    @Transactional(readOnly = true)
    public Download download(Long ticketId, Long attachmentId, CurrentUser user) {
        Ticket ticket = ticketService.findEntity(ticketId);
        TicketAccess.assertCanView(ticket, user);
        Attachment attachment = attachments.findByIdAndTicketId(attachmentId, ticketId)
                .orElseThrow(() -> new NotFoundException("Pièce jointe introuvable : " + attachmentId));
        return new Download(attachment, storage.load(attachment.getStorageKey()));
    }
}
