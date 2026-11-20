package com.smartops.ticketservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 30, unique = true)
    private String reference;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 10000)
    private String description;

    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(name = "department_id")
    private Long departmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_by_email", nullable = false, length = 255)
    private String createdByEmail;

    @Column(name = "assigned_to")
    private Long assignedTo;

    @Column(name = "estimated_resolution_minutes")
    private Integer estimatedResolutionMinutes;

    @Column(name = "resolution_details", length = 10000)
    private String resolutionDetails;

    @Column(name = "sla_started_at", nullable = false)
    private Instant slaStartedAt;

    @Column(name = "sla_response_due", nullable = false)
    private Instant slaResponseDue;

    @Column(name = "sla_resolution_due", nullable = false)
    private Instant slaResolutionDue;

    @Column(name = "sla_paused_at")
    private Instant slaPausedAt;

    @Column(name = "sla_warning_sent", nullable = false)
    private boolean slaWarningSent;

    @Column(name = "sla_breached", nullable = false)
    private boolean slaBreached;

    @Column(name = "first_response_at")
    private Instant firstResponseAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "reopen_count", nullable = false)
    private int reopenCount;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Ticket() {
    }

    public Ticket(String title, String description, Category category, Long departmentId, Priority priority,
                  Long createdBy, String createdByEmail) {
        this.title = title;
        this.description = description;
        this.category = category;
        this.departmentId = departmentId;
        this.priority = priority;
        this.status = TicketStatus.OPEN;
        this.createdBy = createdBy;
        this.createdByEmail = createdByEmail;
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

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Category getCategory() { return category; }
    public void setCategory(Category category) { this.category = category; }
    public Long getDepartmentId() { return departmentId; }
    public void setDepartmentId(Long departmentId) { this.departmentId = departmentId; }
    public Priority getPriority() { return priority; }
    public void setPriority(Priority priority) { this.priority = priority; }
    public TicketStatus getStatus() { return status; }
    public void setStatus(TicketStatus status) { this.status = status; }
    public Long getCreatedBy() { return createdBy; }
    public String getCreatedByEmail() { return createdByEmail; }
    public Long getAssignedTo() { return assignedTo; }
    public void setAssignedTo(Long assignedTo) { this.assignedTo = assignedTo; }
    public Integer getEstimatedResolutionMinutes() { return estimatedResolutionMinutes; }
    public void setEstimatedResolutionMinutes(Integer minutes) { this.estimatedResolutionMinutes = minutes; }
    public String getResolutionDetails() { return resolutionDetails; }
    public void setResolutionDetails(String resolutionDetails) { this.resolutionDetails = resolutionDetails; }
    public Instant getSlaStartedAt() { return slaStartedAt; }
    public void setSlaStartedAt(Instant slaStartedAt) { this.slaStartedAt = slaStartedAt; }
    public Instant getSlaResponseDue() { return slaResponseDue; }
    public void setSlaResponseDue(Instant slaResponseDue) { this.slaResponseDue = slaResponseDue; }
    public Instant getSlaResolutionDue() { return slaResolutionDue; }
    public void setSlaResolutionDue(Instant slaResolutionDue) { this.slaResolutionDue = slaResolutionDue; }
    public Instant getSlaPausedAt() { return slaPausedAt; }
    public void setSlaPausedAt(Instant slaPausedAt) { this.slaPausedAt = slaPausedAt; }
    public boolean isSlaWarningSent() { return slaWarningSent; }
    public void setSlaWarningSent(boolean slaWarningSent) { this.slaWarningSent = slaWarningSent; }
    public boolean isSlaBreached() { return slaBreached; }
    public void setSlaBreached(boolean slaBreached) { this.slaBreached = slaBreached; }
    public Instant getFirstResponseAt() { return firstResponseAt; }
    public void setFirstResponseAt(Instant firstResponseAt) { this.firstResponseAt = firstResponseAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
    public int getReopenCount() { return reopenCount; }
    public void setReopenCount(int reopenCount) { this.reopenCount = reopenCount; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
