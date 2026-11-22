package com.smartops.notificationservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "notification_attempts")
public class NotificationAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notification_id", nullable = false)
    private Long notificationId;

    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;

    @Column(nullable = false)
    private boolean success;

    @Column(length = 500)
    private String error;

    protected NotificationAttempt() {
    }

    public NotificationAttempt(Long notificationId, Instant attemptedAt, boolean success, String error) {
        this.notificationId = notificationId;
        this.attemptedAt = attemptedAt;
        this.success = success;
        this.error = error;
    }

    public Long getId() { return id; }
    public Long getNotificationId() { return notificationId; }
    public Instant getAttemptedAt() { return attemptedAt; }
    public boolean isSuccess() { return success; }
    public String getError() { return error; }
}
