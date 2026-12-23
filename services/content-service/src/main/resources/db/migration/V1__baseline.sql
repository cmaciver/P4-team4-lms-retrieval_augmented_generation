-- content-service baseline schema (MySQL 8.4). Flyway owns this; never edit after it is applied: add V2__... instead.
-- Ids are BIGINT, like the P2 baseline and the other services (contracts/events use integer ids).
-- Event ids (eventId in every Kafka envelope) stay UUIDs.

CREATE TABLE course_ref (
  course_id   BIGINT      NOT NULL PRIMARY KEY,
  trainer_id  BIGINT      NOT NULL,
  status      VARCHAR(20) NOT NULL,          -- PUBLISHED / ARCHIVED
  synced_at   DATETIME(6) NOT NULL
);

CREATE TABLE enrolment_ref (
  course_id   BIGINT      NOT NULL,
  learner_id  BIGINT      NOT NULL,
  status      VARCHAR(20) NOT NULL,          -- PENDING / CONFIRMED / CANCELLED / COMPLETED
  synced_at   DATETIME(6) NOT NULL,
  PRIMARY KEY (course_id, learner_id)
);

CREATE TABLE course_module (
  id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  course_id   BIGINT       NOT NULL,
  position    INT          NOT NULL,
  title       VARCHAR(200) NOT NULL,
  created_at  DATETIME(6)  NOT NULL,
  updated_at  DATETIME(6)  NOT NULL,
  created_by  BIGINT,
  version     BIGINT       NOT NULL DEFAULT 0,
  CONSTRAINT uk_module_course_position UNIQUE (course_id, position),
  CONSTRAINT fk_module_course FOREIGN KEY (course_id) REFERENCES course_ref (course_id)
);

CREATE TABLE lesson (
  id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
  module_id        BIGINT        NOT NULL,
  position         INT           NOT NULL,
  title            VARCHAR(200)  NOT NULL,
  type             VARCHAR(10)   NOT NULL,   -- VIDEO / TEXT / PDF
  body_text        MEDIUMTEXT,
  resource_url     VARCHAR(1000),
  duration_minutes INT,
  is_required      BOOLEAN       NOT NULL DEFAULT TRUE,
  created_at       DATETIME(6)   NOT NULL,
  updated_at       DATETIME(6)   NOT NULL,
  created_by       BIGINT,
  version          BIGINT        NOT NULL DEFAULT 0,
  CONSTRAINT uk_lesson_module_position UNIQUE (module_id, position),
  CONSTRAINT fk_lesson_module FOREIGN KEY (module_id) REFERENCES course_module (id) ON DELETE CASCADE
);

CREATE TABLE lesson_progress (
  id               BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  learner_id       BIGINT      NOT NULL,
  lesson_id        BIGINT      NOT NULL,
  status           VARCHAR(20) NOT NULL,     -- NOT_STARTED / IN_PROGRESS / COMPLETED
  completed_at     DATETIME(6),
  last_accessed_at DATETIME(6),
  created_at       DATETIME(6) NOT NULL,
  updated_at       DATETIME(6) NOT NULL,
  created_by       BIGINT,
  version          BIGINT      NOT NULL DEFAULT 0,
  CONSTRAINT uk_progress_learner_lesson UNIQUE (learner_id, lesson_id),
  CONSTRAINT fk_progress_lesson FOREIGN KEY (lesson_id) REFERENCES lesson (id) ON DELETE CASCADE
);

-- Transactional outbox: messages waiting to be sent to Kafka (see OutboxRelay).
CREATE TABLE outbox_event (
  id             CHAR(36)     NOT NULL PRIMARY KEY,   -- = eventId in the envelope
  aggregate_type VARCHAR(50)  NOT NULL,
  aggregate_id   VARCHAR(64)  NOT NULL,
  event_type     VARCHAR(50)  NOT NULL,               -- LessonCompleted / CourseCompleted / ...
  topic          VARCHAR(100) NOT NULL,
  message_key    VARCHAR(64)  NOT NULL,               -- e.g. learnerId
  payload        JSON         NOT NULL,               -- the whole envelope
  created_at     DATETIME(6)  NOT NULL,
  published_at   DATETIME(6),
  INDEX ix_outbox_unpublished (published_at, created_at)
);

-- Incoming eventIds already handled, so redelivered messages are skipped.
CREATE TABLE processed_events (
  event_id     CHAR(36)    NOT NULL PRIMARY KEY,
  processed_at DATETIME(6) NOT NULL
);
