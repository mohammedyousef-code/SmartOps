package com.smartops.interventionservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "intervention_actions")
public class InterventionAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "intervention_id", nullable = false)
    private Long interventionId;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(name = "performed_by", nullable = false)
    private Long performedBy;

    @Column(name = "performed_at", nullable = false)
    private Instant performedAt;

    protected InterventionAction() {
    }

    public InterventionAction(Long interventionId, String description, Long performedBy, Instant performedAt) {
        this.interventionId = interventionId;
        this.description = description;
        this.performedBy = performedBy;
        this.performedAt = performedAt;
    }

    public Long getId() { return id; }
    public Long getInterventionId() { return interventionId; }
    public String getDescription() { return description; }
    public Long getPerformedBy() { return performedBy; }
    public Instant getPerformedAt() { return performedAt; }
}
