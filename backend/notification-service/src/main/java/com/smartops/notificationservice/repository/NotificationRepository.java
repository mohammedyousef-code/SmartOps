package com.smartops.notificationservice.repository;

import com.smartops.notificationservice.domain.EmailStatus;
import com.smartops.notificationservice.domain.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByRecipientIdAndInAppTrue(Long recipientId, Pageable pageable);

    Page<Notification> findByRecipientIdAndInAppTrueAndReadAtIsNull(Long recipientId, Pageable pageable);

    long countByRecipientIdAndInAppTrueAndReadAtIsNull(Long recipientId);

    Optional<Notification> findByIdAndRecipientId(Long id, Long recipientId);

    List<Notification> findTop20ByEmailStatusAndNextAttemptAtBeforeOrderByIdAsc(EmailStatus status, Instant now);

    List<Notification> findTop50ByEmailStatusOrderByIdDesc(EmailStatus status);

    @Modifying
    @Query("update Notification n set n.readAt = :now "
            + "where n.recipientId = :userId and n.inApp = true and n.readAt is null")
    int markAllRead(@Param("userId") Long userId, @Param("now") Instant now);
}
