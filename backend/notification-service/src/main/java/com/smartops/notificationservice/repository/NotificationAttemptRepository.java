package com.smartops.notificationservice.repository;

import com.smartops.notificationservice.domain.NotificationAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationAttemptRepository extends JpaRepository<NotificationAttempt, Long> {
}
