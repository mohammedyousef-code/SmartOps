package com.smartops.ticketservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Suggestion de l'IA (événement TicketAnalyzed) : jamais appliquée automatiquement, un administrateur décide. */
@Entity
@Table(name = "ai_suggestions")
public class AiSuggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "category_code", length = 50)
    private String categoryCode;

    @Column(length = 20)
    private String priority;

    @Column(length = 10000)
    private String summary;

    /** Tableau JSON d'identifiants de tickets similaires. */
    @Column(name = "similar_ticket_ids")
    private String similarTicketIds;

    @Column(nullable = false, length = 20)
    private String source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiSuggestionStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AiSuggestion() {
    }

    public AiSuggestion(Long ticketId, String categoryCode, String priority, String summary, String similarTicketIds,
                        String source, AiSuggestionStatus status, Instant createdAt) {
        this.ticketId = ticketId;
        this.categoryCode = categoryCode;
        this.priority = priority;
        this.summary = summary;
        this.similarTicketIds = similarTicketIds;
        this.source = source;
        this.status = status;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getTicketId() { return ticketId; }
    public String getCategoryCode() { return categoryCode; }
    public String getPriority() { return priority; }
    public String getSummary() { return summary; }
    public String getSimilarTicketIds() { return similarTicketIds; }
    public String getSource() { return source; }
    public AiSuggestionStatus getStatus() { return status; }
    public void setStatus(AiSuggestionStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
}
