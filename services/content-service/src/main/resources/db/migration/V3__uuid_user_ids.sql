-- User ids are UUIDs (team decision 2026-12-18: identity-service issues UUID user ids, and the
-- login token's "sub" is that UUID). Course, module, lesson and enrollment ids stay BIGINT.
-- Stored as CHAR(36) text, like outbox_event.id.

ALTER TABLE course_ref      MODIFY COLUMN trainer_id CHAR(36) NOT NULL;
ALTER TABLE enrolment_ref   MODIFY COLUMN learner_id CHAR(36) NOT NULL;
ALTER TABLE course_module   MODIFY COLUMN created_by CHAR(36) NULL;
ALTER TABLE lesson          MODIFY COLUMN created_by CHAR(36) NULL;
ALTER TABLE lesson_progress MODIFY COLUMN learner_id CHAR(36) NOT NULL,
                            MODIFY COLUMN created_by CHAR(36) NULL;
