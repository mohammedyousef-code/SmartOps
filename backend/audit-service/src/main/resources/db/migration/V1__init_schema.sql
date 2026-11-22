-- smartops_audit_db : journal d'audit en AJOUT SEUL (aucun UPDATE / DELETE applicatif)
CREATE TABLE audit_events (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    event_id       CHAR(36)     NOT NULL,
    event_type     VARCHAR(100) NOT NULL,
    routing_key    VARCHAR(100) NULL,
    producer       VARCHAR(100) NULL,
    actor_id       BIGINT       NULL,
    entity_type    VARCHAR(50)  NOT NULL,
    entity_id      VARCHAR(64)  NULL,
    correlation_id VARCHAR(64)  NULL,
    payload        JSON         NOT NULL,
    occurred_at    DATETIME(6)  NOT NULL,
    recorded_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_audit_event_id UNIQUE (event_id),
    INDEX idx_audit_entity (entity_type, entity_id),
    INDEX idx_audit_actor (actor_id),
    INDEX idx_audit_type (event_type),
    INDEX idx_audit_occurred (occurred_at)
) ENGINE=InnoDB;
