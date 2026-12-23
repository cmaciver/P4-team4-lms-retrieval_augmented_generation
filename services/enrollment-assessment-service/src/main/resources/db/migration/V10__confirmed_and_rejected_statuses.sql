ALTER TABLE enrollments DROP CHECK chk_enrollment_status;

UPDATE enrollments SET status = 'CONFIRMED' WHERE status = 'ACTIVE';
UPDATE enrollments SET status = 'REJECTED' WHERE status = 'CANCELLED';

ALTER TABLE enrollments
    ADD CONSTRAINT chk_enrollment_status
    CHECK (status IN ('PENDING', 'CONFIRMED', 'COMPLETED', 'REJECTED'));
