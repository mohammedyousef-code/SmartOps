package com.smartops.ticketservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "assignment_rejections")
public class AssignmentRejection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "technician_id", nullable = false)
    private Long technicianId;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AssignmentRejection() {
    }

    public AssignmentRejection(Long ticketId, Long technicianId, String reason, Instant createdAt) {
        this.ticketId = ticketId;
        this.technicianId = technicianId;
        this.reason = reason;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getTicketId() { return ticketId; }
    public Long getTechnicianId() { return technicianId; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
