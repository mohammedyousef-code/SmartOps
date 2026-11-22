package com.smartops.notificationservice.service;

import com.smartops.notificationservice.domain.EmailStatus;
import com.smartops.notificationservice.domain.Notification;
import com.smartops.notificationservice.dto.DeliveryFailureResponse;
import com.smartops.notificationservice.dto.NotificationResponse;
import com.smartops.notificationservice.dto.PageResponse;
import com.smartops.notificationservice.exception.NotFoundException;
import com.smartops.notificationservice.repository.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class InAppNotificationService {

    private final NotificationRepository notifications;

    public InAppNotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(Long userId, boolean unreadOnly, Pageable pageable) {
        Page<Notification> page = unreadOnly
                ? notifications.findByRecipientIdAndInAppTrueAndReadAtIsNull(userId, pageable)
                : notifications.findByRecipientIdAndInAppTrue(userId, pageable);
        return PageResponse.from(page.map(NotificationResponse::from));
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notifications.countByRecipientIdAndInAppTrueAndReadAtIsNull(userId);
    }

    @Transactional
    public void markRead(Long id, Long userId) {
        Notification notification = notifications.findByIdAndRecipientId(id, userId)
                .orElseThrow(() -> new NotFoundException("Notification introuvable : " + id));
        notification.markRead(Instant.now());
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notifications.markAllRead(userId, Instant.now());
    }

    /** Emails abandonnés après toutes les tentatives (supervision administrateur). */
    @Transactional(readOnly = true)
    public List<DeliveryFailureResponse> deliveryFailures() {
        return notifications.findTop50ByEmailStatusOrderByIdDesc(EmailStatus.FAILED).stream()
                .map(DeliveryFailureResponse::from).toList();
    }
}
