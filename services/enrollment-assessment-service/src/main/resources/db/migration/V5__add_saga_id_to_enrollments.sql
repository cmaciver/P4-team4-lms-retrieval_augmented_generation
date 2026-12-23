-- ============================================================
-- V5: Add Saga correlation ID to enrollments
-- M4: Enrollment and Assessment Service
-- Database: enrollment_db
-- ============================================================

ALTER TABLE enrollments
    ADD COLUMN saga_id VARCHAR(36) NULL;

CREATE INDEX idx_enrollment_saga
    ON enrollments (saga_id);