package com.smartops.notificationservice.dto;

import com.smartops.notificationservice.domain.Notification;

import java.time.Instant;

public record NotificationResponse(Long id, String type, String title, String body, Long ticketId,
                                   boolean read, Instant createdAt, Instant readAt) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getTicketId(),
                n.getReadAt() != null, n.getCreatedAt(), n.getReadAt());
    }
}
