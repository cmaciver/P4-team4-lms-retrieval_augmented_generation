-- notification-reporting-service: MySQL 8.0
-- Owns: notifications, processed_events, and the read-model projections used by the admin report.
-- No foreign keys to other services; user/course/enrolment ids are opaque strings.

CREATE TABLE notifications
(
    notification_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    recipient_id    VARCHAR(64)   NOT NULL,
    type            VARCHAR(40)   NOT NULL,
    title           VARCHAR(200)  NOT NULL,
    message         VARCHAR(2000) NULL,
    status          VARCHAR(20)   NOT NULL DEFAULT 'UNREAD',
    reference_type  VARCHAR(40)   NULL,
    reference_id    VARCHAR(64)   NULL,
    source_event_id VARCHAR(64)   NULL,
    created_at      TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at      TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT chk_notification_status CHECK (status IN ('UNREAD', 'READ', 'ARCHIVED')),
    CONSTRAINT uk_notification_event UNIQUE (source_event_id, recipient_id, type),
    INDEX idx_notification_recipient (recipient_id, status),
    INDEX idx_notification_recipient_created (recipient_id, created_at)
);

CREATE TABLE processed_events
(
    event_id     VARCHAR(64)  PRIMARY KEY,
    processed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE user_projection
(
    user_id   VARCHAR(64) PRIMARY KEY,
    full_name VARCHAR(150) NULL,
    status    VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE user_projection_roles
(
    user_id   VARCHAR(64) NOT NULL,
    role_name VARCHAR(20) NOT NULL,
    PRIMARY KEY (user_id, role_name),
    CONSTRAINT fk_upr_user FOREIGN KEY (user_id) REFERENCES user_projection (user_id) ON DELETE CASCADE
);

CREATE TABLE course_projection
(
    course_id  VARCHAR(64) PRIMARY KEY,
    title      VARCHAR(200) NULL,
    trainer_id VARCHAR(64)  NULL,
    status     VARCHAR(20)  NOT NULL,
    INDEX idx_course_projection_status (status)
);

CREATE TABLE enrolment_projection
(
    enrolment_id       VARCHAR(64) PRIMARY KEY,
    learner_id         VARCHAR(64) NOT NULL,
    course_id          VARCHAR(64) NOT NULL,
    status             VARCHAR(20) NOT NULL,
    completion_percent INT         NOT NULL DEFAULT 0,
    INDEX idx_enrolment_projection_course (course_id, status),
    INDEX idx_enrolment_projection_learner (learner_id, course_id)
);

CREATE TABLE review_projection
(
    review_id         VARCHAR(64) PRIMARY KEY,
    course_id         VARCHAR(64) NOT NULL,
    learner_id        VARCHAR(64) NULL,
    rating            INT         NOT NULL DEFAULT 0,
    moderation_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    INDEX idx_review_projection_course (course_id, moderation_status)
);

CREATE TABLE attempt_projection
(
    attempt_id VARCHAR(64) PRIMARY KEY,
    learner_id VARCHAR(64) NOT NULL,
    course_id  VARCHAR(64) NULL,
    passed     BOOLEAN     NOT NULL DEFAULT 0
);
