package com.smartops.notificationservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Copie locale d'un utilisateur (alimentée par les événements user.*). */
@Entity
@Table(name = "recipients")
public class Recipient {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 255)
    private String email;

    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;

    @Column(nullable = false, length = 20)
    private String role;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "source_event_at", nullable = false)
    private Instant sourceEventAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Recipient() {
    }

    public Recipient(Long userId, String email, String fullName, String role, boolean active, Instant sourceEventAt) {
        this.userId = userId;
        update(email, fullName, role, active, sourceEventAt);
    }

    public final void update(String email, String fullName, String role, boolean active, Instant sourceEventAt) {
        this.email = email;
        this.fullName = fullName;
        this.role = role;
        this.active = active;
        this.sourceEventAt = sourceEventAt;
        this.updatedAt = Instant.now();
    }

    public Long getUserId() { return userId; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getRole() { return role; }
    public boolean isActive() { return active; }
    public Instant getSourceEventAt() { return sourceEventAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
