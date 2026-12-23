-- Assessments belong to a course (the frontend lists them by course) as well as a module
ALTER TABLE assessments ADD COLUMN course_id BIGINT NULL;
CREATE INDEX idx_assessment_by_course ON assessments (course_id);

-- A course is complete when its required lessons are done AND every published assessment is passed
ALTER TABLE enrollments ADD COLUMN lessons_completed BOOLEAN NOT NULL DEFAULT 0;
ALTER TABLE enrollments ADD COLUMN progress_percent INT NOT NULL DEFAULT 0;

-- Local copies of other services' facts, kept up to date from Kafka (see ReferenceDataListener)
CREATE TABLE course_ref (
    course_id  BIGINT PRIMARY KEY,
    title      VARCHAR(200) NOT NULL,
    trainer_id CHAR(36) NOT NULL,
    status     VARCHAR(20) NOT NULL
);

CREATE TABLE user_ref (
    user_id   CHAR(36) PRIMARY KEY,
    full_name VARCHAR(255) NULL,
    email     VARCHAR(255) NULL
);
