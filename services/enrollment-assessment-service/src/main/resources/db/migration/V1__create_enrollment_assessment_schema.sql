
-- ============================================================
-- M4: Enrollment and Assessment Service
-- Database: enrollment_db
-- MySQL 8.4
-- ============================================================

-- ------------------------------------------------------------
-- 1. ENROLLMENTS
-- ------------------------------------------------------------

CREATE TABLE enrollments
(
    enrollment_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id       BIGINT NOT NULL,
    course_id     BIGINT NOT NULL,

    status        VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    CONSTRAINT chk_enrollment_status
        CHECK (status IN ('ACTIVE', 'COMPLETED', 'CANCELLED')),

    enrolled_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at  TIMESTAMP NULL,

    CONSTRAINT uk_enroll_user_course
        UNIQUE (user_id, course_id),

    INDEX idx_enrollment_course (course_id),

    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT NULL,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                  ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT NULL
) ENGINE=InnoDB;


-- ------------------------------------------------------------
-- 2. ASSESSMENTS
-- ------------------------------------------------------------

CREATE TABLE assessments
(
    assessment_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    module_id     BIGINT NOT NULL,
    sequence_no   INT NOT NULL,

    CONSTRAINT uk_assessment_module_seq
        UNIQUE (module_id, sequence_no),

    title         VARCHAR(200) NOT NULL,
    description   VARCHAR(2000) NULL,

    pass_score    DECIMAL(5, 2) NULL,
    max_score     DECIMAL(5, 2) NULL,

    status        VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    CONSTRAINT chk_assessment_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),

    max_attempts  INT NULL,
    CONSTRAINT chk_assessment_max_attempts
        CHECK (max_attempts IS NULL OR max_attempts >= 1),

    INDEX idx_assessment_course (module_id),

    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT NULL,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                  ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT NULL
) ENGINE=InnoDB;


-- ------------------------------------------------------------
-- 3. QUESTIONS
-- ------------------------------------------------------------

CREATE TABLE questions
(
    question_id   BIGINT PRIMARY KEY AUTO_INCREMENT,
    assessment_id BIGINT NOT NULL,

    body          VARCHAR(500) NOT NULL,
    sequence_no   INT NOT NULL,

    CONSTRAINT uk_question_assessment_seq
        UNIQUE (assessment_id, sequence_no),

    CONSTRAINT fk_question_assessment
        FOREIGN KEY (assessment_id)
        REFERENCES assessments (assessment_id),

    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT NULL,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                  ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT NULL
) ENGINE=InnoDB;


-- ------------------------------------------------------------
-- 4. ANSWERS
-- ------------------------------------------------------------

CREATE TABLE answers
(
    answer_id   BIGINT PRIMARY KEY AUTO_INCREMENT,
    question_id BIGINT NOT NULL,

    body        VARCHAR(100) NOT NULL,
    is_correct  BOOLEAN NULL,

    CONSTRAINT fk_answer_question
        FOREIGN KEY (question_id)
        REFERENCES questions (question_id),

    created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT NULL,
    updated_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                ON UPDATE CURRENT_TIMESTAMP,
    updated_by  BIGINT NULL
) ENGINE=InnoDB;


-- ------------------------------------------------------------
-- 5. ATTEMPTS
-- ------------------------------------------------------------

CREATE TABLE attempts
(
    attempt_id    BIGINT PRIMARY KEY AUTO_INCREMENT,
    assessment_id BIGINT NOT NULL,
    user_id       BIGINT NOT NULL,

    score         DECIMAL(5, 2) NULL,
    passed        BOOLEAN NOT NULL DEFAULT 0,

    submitted_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    evaluated_at  TIMESTAMP NULL,

    INDEX idx_attempt_assessment (assessment_id),
    INDEX idx_attempt_learner (user_id),

    CONSTRAINT fk_attempt_assessment
        FOREIGN KEY (assessment_id)
        REFERENCES assessments (assessment_id),

    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT NULL,
    updated_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                  ON UPDATE CURRENT_TIMESTAMP,
    updated_by    BIGINT NULL
) ENGINE=InnoDB;


-- ------------------------------------------------------------
-- 6. ATTEMPT ANSWERS
-- Stores the option selected for each question in an attempt.
-- ------------------------------------------------------------

CREATE TABLE attempt_answers
(
    attempt_answer_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    attempt_id        BIGINT NOT NULL,
    question_id       BIGINT NOT NULL,
    answer_id         BIGINT NOT NULL,

    is_correct        BOOLEAN NOT NULL DEFAULT 0,

    CONSTRAINT uk_attempt_question
        UNIQUE (attempt_id, question_id),

    CONSTRAINT fk_aa_attempt
        FOREIGN KEY (attempt_id)
        REFERENCES attempts (attempt_id),

    CONSTRAINT fk_aa_question
        FOREIGN KEY (question_id)
        REFERENCES questions (question_id),

    CONSTRAINT fk_aa_answer
        FOREIGN KEY (answer_id)
        REFERENCES answers (answer_id),

    created_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by        BIGINT NULL,
    updated_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                      ON UPDATE CURRENT_TIMESTAMP,
    updated_by        BIGINT NULL
) ENGINE=InnoDB;
