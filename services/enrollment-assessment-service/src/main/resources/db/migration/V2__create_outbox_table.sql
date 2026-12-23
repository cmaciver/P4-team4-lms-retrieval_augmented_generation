
CREATE TABLE outbox_events (
    event_id CHAR(36) NOT NULL,

    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id VARCHAR(100) NOT NULL,

    event_type VARCHAR(100) NOT NULL,
    topic VARCHAR(150) NOT NULL,
    message_key VARCHAR(150) NOT NULL,

    payload JSON NOT NULL,
    trace_id VARCHAR(100),

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMP NULL,

    last_error TEXT,

    PRIMARY KEY (event_id),

    INDEX idx_outbox_status_created (status, created_at),
    INDEX idx_outbox_aggregate (aggregate_type, aggregate_id),

    CONSTRAINT chk_outbox_status
        CHECK (status IN ('PENDING', 'PUBLISHED')),

    CONSTRAINT chk_outbox_attempts
        CHECK (attempts >= 0)
);
