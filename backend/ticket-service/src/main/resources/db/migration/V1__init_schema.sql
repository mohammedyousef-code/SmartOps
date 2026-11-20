-- smartops_tickets_db : schéma initial du ticket-service
-- Les identifiants d'utilisateurs / départements appartiennent à d'autres services : pas de clé étrangère.

CREATE TABLE categories (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    code                VARCHAR(50)  NOT NULL,
    name                VARCHAR(100) NOT NULL,
    required_skill_code VARCHAR(50)  NULL,
    active              BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uk_categories_code UNIQUE (code)
) ENGINE=InnoDB;

CREATE TABLE sla_policies (
    priority              VARCHAR(20) NOT NULL,
    response_minutes      INT         NOT NULL,
    resolution_minutes    INT         NOT NULL,
    warning_threshold_pct INT         NOT NULL DEFAULT 80,
    PRIMARY KEY (priority),
    CONSTRAINT chk_sla_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_sla_minutes CHECK (response_minutes > 0 AND resolution_minutes >= response_minutes),
    CONSTRAINT chk_sla_warning CHECK (warning_threshold_pct BETWEEN 50 AND 99)
) ENGINE=InnoDB;

CREATE TABLE tickets (
    id                           BIGINT       NOT NULL AUTO_INCREMENT,
    reference                    VARCHAR(30)  NULL,
    title                        VARCHAR(200) NOT NULL,
    description                  TEXT         NOT NULL,
    category_id                  BIGINT       NOT NULL,
    department_id                BIGINT       NULL,
    priority                     VARCHAR(20)  NOT NULL,
    status                       VARCHAR(20)  NOT NULL,
    created_by                   BIGINT       NOT NULL,
    created_by_email             VARCHAR(255) NOT NULL,
    assigned_to                  BIGINT       NULL,
    estimated_resolution_minutes INT          NULL,
    resolution_details           TEXT         NULL,
    sla_started_at               DATETIME(6)  NOT NULL,
    sla_response_due             DATETIME(6)  NOT NULL,
    sla_resolution_due           DATETIME(6)  NOT NULL,
    sla_paused_at                DATETIME(6)  NULL,
    sla_warning_sent             BOOLEAN      NOT NULL DEFAULT FALSE,
    sla_breached                 BOOLEAN      NOT NULL DEFAULT FALSE,
    first_response_at            DATETIME(6)  NULL,
    resolved_at                  DATETIME(6)  NULL,
    closed_at                    DATETIME(6)  NULL,
    reopen_count                 INT          NOT NULL DEFAULT 0,
    version                      BIGINT       NOT NULL DEFAULT 0,
    created_at                   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at                   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_tickets_reference UNIQUE (reference),
    CONSTRAINT chk_tickets_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_tickets_status CHECK (status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'PENDING', 'RESOLVED', 'CLOSED', 'REOPENED')),
    CONSTRAINT fk_tickets_category FOREIGN KEY (category_id) REFERENCES categories (id),
    INDEX idx_tickets_status_priority (status, priority),
    INDEX idx_tickets_assigned_status (assigned_to, status),
    INDEX idx_tickets_created_by (created_by),
    INDEX idx_tickets_department (department_id),
    INDEX idx_tickets_sla_due (sla_resolution_due),
    INDEX idx_tickets_resolved_at (resolved_at)
) ENGINE=InnoDB;

CREATE TABLE ticket_status_history (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    ticket_id   BIGINT        NOT NULL,
    from_status VARCHAR(20)   NULL,
    to_status   VARCHAR(20)   NOT NULL,
    changed_by  BIGINT        NULL,
    reason      VARCHAR(1000) NULL,
    changed_at  DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_history_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    INDEX idx_history_ticket (ticket_id, id)
) ENGINE=InnoDB;

CREATE TABLE comments (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    ticket_id    BIGINT       NOT NULL,
    author_id    BIGINT       NOT NULL,
    author_email VARCHAR(255) NOT NULL,
    content      TEXT         NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_comments_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    INDEX idx_comments_ticket (ticket_id, created_at)
) ENGINE=InnoDB;

CREATE TABLE attachments (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    ticket_id    BIGINT       NOT NULL,
    filename     VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    storage_key  VARCHAR(255) NOT NULL,
    uploaded_by  BIGINT       NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attachments_key UNIQUE (storage_key),
    CONSTRAINT fk_attachments_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    INDEX idx_attachments_ticket (ticket_id)
) ENGINE=InnoDB;

CREATE TABLE assignment_rejections (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    ticket_id     BIGINT        NOT NULL,
    technician_id BIGINT        NOT NULL,
    reason        VARCHAR(1000) NOT NULL,
    created_at    DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_rejections_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    INDEX idx_rejections_ticket (ticket_id)
) ENGINE=InnoDB;

-- Suggestions de l'IA (alimentée par l'événement ticket.analyzed, Phase 4/6)
CREATE TABLE ai_suggestions (
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    ticket_id          BIGINT      NOT NULL,
    category_code      VARCHAR(50) NULL,
    priority           VARCHAR(20) NULL,
    summary            TEXT        NULL,
    similar_ticket_ids JSON        NULL,
    source             VARCHAR(20) NOT NULL DEFAULT 'LLM',
    status             VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at         DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_ai_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    INDEX idx_ai_ticket (ticket_id)
) ENGINE=InnoDB;

-- Outbox transactionnelle : l'événement est écrit dans la MÊME transaction que le changement métier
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

-- Idempotence des consommateurs (utilisée en Phase 4)
CREATE TABLE processed_events (
    event_id     CHAR(36)     NOT NULL,
    consumer     VARCHAR(100) NOT NULL,
    processed_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (event_id, consumer)
) ENGINE=InnoDB;
