-- smartops_notifications_db : schéma initial du notification-service

-- Copie locale des destinataires, alimentée par les événements user.* (cohérence à terme)
CREATE TABLE recipients (
    user_id         BIGINT       NOT NULL,
    email           VARCHAR(255) NOT NULL,
    full_name       VARCHAR(200) NOT NULL,
    role            VARCHAR(20)  NOT NULL,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    source_event_at DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (user_id),
    INDEX idx_recipients_role (role, active)
) ENGINE=InnoDB;

CREATE TABLE notifications (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    recipient_id    BIGINT        NULL,
    recipient_email VARCHAR(255)  NOT NULL,
    event_id        CHAR(36)      NOT NULL,
    type            VARCHAR(50)   NOT NULL,
    title           VARCHAR(255)  NOT NULL,
    body            TEXT          NOT NULL,
    ticket_id       BIGINT        NULL,
    in_app          BOOLEAN       NOT NULL DEFAULT TRUE,
    read_at         DATETIME(6)   NULL,
    email_status    VARCHAR(20)   NOT NULL,
    email_attempts  INT           NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6)   NULL,
    last_error      VARCHAR(500)  NULL,
    sent_at         DATETIME(6)   NULL,
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_notifications_event_recipient UNIQUE (event_id, recipient_email),
    CONSTRAINT chk_notifications_email_status CHECK (email_status IN ('PENDING', 'SENT', 'FAILED')),
    INDEX idx_notifications_recipient (recipient_id, read_at, id),
    INDEX idx_notifications_email_due (email_status, next_attempt_at)
) ENGINE=InnoDB;

CREATE TABLE notification_attempts (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    notification_id BIGINT       NOT NULL,
    attempted_at    DATETIME(6)  NOT NULL,
    success         BOOLEAN      NOT NULL,
    error           VARCHAR(500) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_attempts_notification FOREIGN KEY (notification_id) REFERENCES notifications (id),
    INDEX idx_attempts_notification (notification_id, id)
) ENGINE=InnoDB;

CREATE TABLE processed_events (
    event_id     CHAR(36)     NOT NULL,
    consumer     VARCHAR(100) NOT NULL,
    processed_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (event_id, consumer)
) ENGINE=InnoDB;
