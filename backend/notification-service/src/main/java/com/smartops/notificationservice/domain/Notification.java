package com.smartops.notificationservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/** Une notification = un message in-app (si in_app) + un email à envoyer avec réessais. */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recipient_id")
    private Long recipientId;

    @Column(name = "recipient_email", nullable = false, length = 255)
    private String recipientEmail;

    @Column(name = "event_id", nullable = false, length = 36)
    private String eventId;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, length = 10000)
    private String body;

    @Column(name = "ticket_id")
    private Long ticketId;

    @Column(name = "in_app", nullable = false)
    private boolean inApp;

    @Column(name = "read_at")
    private Instant readAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "email_status", nullable = false, length = 20)
    private EmailStatus emailStatus = EmailStatus.PENDING;

    @Column(name = "email_attempts", nullable = false)
    private int emailAttempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(Long recipientId, String recipientEmail, String eventId, String type, String title,
                        String body, Long ticketId, boolean inApp, Instant now) {
        this.recipientId = recipientId;
        this.recipientEmail = recipientEmail;
        this.eventId = eventId;
        this.type = type;
        this.title = title;
        this.body = body;
        this.ticketId = ticketId;
        this.inApp = inApp;
        this.createdAt = now;
        this.nextAttemptAt = now;   // à envoyer dès que possible
    }

    public void markSent(Instant now) {
        this.emailStatus = EmailStatus.SENT;
        this.sentAt = now;
        this.emailAttempts++;
        this.nextAttemptAt = null;
        this.lastError = null;
    }

    /** nextAttempt null = abandon définitif (statut FAILED). */
    public void recordFailure(String error, Instant nextAttempt) {
        this.emailAttempts++;
        this.lastError = error;
        if (nextAttempt == null) {
            this.emailStatus = EmailStatus.FAILED;
            this.nextAttemptAt = null;
        } else {
            this.nextAttemptAt = nextAttempt;
        }
    }

    public void markRead(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    public Long getId() { return id; }
    public Long getRecipientId() { return recipientId; }
    public String getRecipientEmail() { return recipientEmail; }
    public String getEventId() { return eventId; }
    public String getType() { return type; }
    public String getTitle() { return title; }
    public String getBody() { return body; }
    public Long getTicketId() { return ticketId; }
    public boolean isInApp() { return inApp; }
    public Instant getReadAt() { return readAt; }
    public EmailStatus getEmailStatus() { return emailStatus; }
    public int getEmailAttempts() { return emailAttempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public Instant getSentAt() { return sentAt; }
    public Instant getCreatedAt() { return createdAt; }
}
