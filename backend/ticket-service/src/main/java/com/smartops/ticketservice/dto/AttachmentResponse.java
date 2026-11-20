package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.Attachment;

import java.time.Instant;

public record AttachmentResponse(Long id, Long ticketId, String filename, String contentType, long sizeBytes,
                                 Long uploadedBy, Instant createdAt) {

    public static AttachmentResponse from(Attachment a) {
        return new AttachmentResponse(a.getId(), a.getTicketId(), a.getFilename(), a.getContentType(),
                a.getSizeBytes(), a.getUploadedBy(), a.getCreatedAt());
    }
}
