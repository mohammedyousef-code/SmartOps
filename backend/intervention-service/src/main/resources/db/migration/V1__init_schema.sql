-- smartops_interventions_db : schéma initial de l'intervention-service
-- ticket_id et technician_id sont des identifiants d'autres services : pas de clé étrangère.

CREATE TABLE interventions (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    ticket_id         BIGINT       NOT NULL,
    ticket_reference  VARCHAR(30)  NULL,
    technician_id     BIGINT       NOT NULL,
    technician_email  VARCHAR(255) NOT NULL,
    description       TEXT         NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    started_at        DATETIME(6)  NULL,
    ended_at          DATETIME(6)  NULL,
    resolution_report TEXT         NULL,
    comments          TEXT         NULL,
    version           BIGINT       NOT NULL DEFAULT 0,
    created_at        DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at        DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT chk_interventions_status CHECK (status IN ('PLANNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    INDEX idx_interventions_ticket (ticket_id),
    INDEX idx_interventions_technician_status (technician_id, status)
) ENGINE=InnoDB;

CREATE TABLE intervention_actions (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    intervention_id BIGINT        NOT NULL,
    description     VARCHAR(1000) NOT NULL,
    performed_by    BIGINT        NOT NULL,
    performed_at    DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_actions_intervention FOREIGN KEY (intervention_id) REFERENCES interventions (id),
    INDEX idx_actions_intervention (intervention_id, id)
) ENGINE=InnoDB;

CREATE TABLE outbox_events (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    event_id       CHAR(36)     NOT NULL,
    aggregate_type VARCHAR(50)  NOT NULL,
    aggregate_id   VARCHAR(64)  NOT NULL,
    event_type     VARCHAR(100) NOT NULL,
    routing_key    VARCHAR(100) NOT NULL,
    payload        JSON         NOT NULL,
    correlation_id VARCHAR(64)  NULL,
    created_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    published_at   DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_outbox_event_id UNIQUE (event_id),
    INDEX idx_outbox_unpublished (published_at, id)
) ENGINE=InnoDB;

CREATE TABLE processed_events (
    event_id     CHAR(36)     NOT NULL,
    consumer     VARCHAR(100) NOT NULL,
    processed_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (event_id, consumer)
) ENGINE=InnoDB;
