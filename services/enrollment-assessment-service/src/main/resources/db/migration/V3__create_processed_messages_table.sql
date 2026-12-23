CREATE TABLE processed_messages (
    event_id CHAR(36) NOT NULL,
    consumer_name VARCHAR(100) NOT NULL,
    processed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (event_id),
    INDEX idx_processed_messages_consumer (consumer_name),
    INDEX idx_processed_messages_processed_at (processed_at)
);