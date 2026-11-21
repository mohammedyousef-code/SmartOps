package com.smartops.interventionservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name = "interventions")
public class Intervention {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "ticket_reference", length = 30)
    private String ticketReference;

    @Column(name = "technician_id", nullable = false)
    private Long technicianId;

    @Column(name = "technician_email", nullable = false, length = 255)
    private String technicianEmail;

    @Column(nullable = false, length = 10000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InterventionStatus status = InterventionStatus.PLANNED;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "resolution_report", length = 10000)
    private String resolutionReport;

    @Column(length = 10000)
    private String comments;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Intervention() {
    }

    public Intervention(Long ticketId, String ticketReference, Long technicianId, String technicianEmail,
                        String description) {
        this.ticketId = ticketId;
        this.ticketReference = ticketReference;
        this.technicianId = technicianId;
        this.technicianEmail = technicianEmail;
        this.description = description;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** Durée de l'intervention en minutes, une fois démarrée et terminée. */
    public Long durationMinutes() {
        return (startedAt == null || endedAt == null) ? null : Duration.between(startedAt, endedAt).toMinutes();
    }

    public Long getId() { return id; }
    public Long getTicketId() { return ticketId; }
    public String getTicketReference() { return ticketReference; }
    public Long getTechnicianId() { return technicianId; }
    public String getTechnicianEmail() { return technicianEmail; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public InterventionStatus getStatus() { return status; }
    public void setStatus(InterventionStatus status) { this.status = status; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getEndedAt() { return endedAt; }
    public void setEndedAt(Instant endedAt) { this.endedAt = endedAt; }
    public String getResolutionReport() { return resolutionReport; }
    public void setResolutionReport(String resolutionReport) { this.resolutionReport = resolutionReport; }
    public String getComments() { return comments; }
    public void setComments(String comments) { this.comments = comments; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
