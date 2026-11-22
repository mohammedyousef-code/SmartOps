package com.smartops.notificationservice.dto;

import com.smartops.notificationservice.domain.Notification;

import java.time.Instant;

public record DeliveryFailureResponse(Long id, String recipientEmail, String title, int attempts,
                                      String lastError, Instant createdAt) {

    public static DeliveryFailureResponse from(Notification n) {
        return new DeliveryFailureResponse(n.getId(), n.getRecipientEmail(), n.getTitle(), n.getEmailAttempts(),
                n.getLastError(), n.getCreatedAt());
    }
}
