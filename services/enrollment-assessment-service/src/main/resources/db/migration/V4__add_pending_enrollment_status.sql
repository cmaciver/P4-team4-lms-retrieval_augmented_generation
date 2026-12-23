
-- ============================================================
-- V4: Add PENDING enrollment status
-- M4: Enrollment and Assessment Service
-- Database: enrollment_db
-- ============================================================

-- Change the default status for newly created enrollments.
ALTER TABLE enrollments
    ALTER COLUMN status SET DEFAULT 'PENDING';

-- Remove the existing enrollment status constraint.
ALTER TABLE enrollments
    DROP CHECK chk_enrollment_status;

-- Recreate the constraint with PENDING included.
ALTER TABLE enrollments
    ADD CONSTRAINT chk_enrollment_status
    CHECK (
        status IN (
            'PENDING',
            'ACTIVE',
            'COMPLETED',
            'CANCELLED'
        )
    );
