-- Demo data for the dev profile only (repeatable, idempotent). Ids are fixed so tests and demos can refer to them.
-- recipient/user ids must equal the JWT "sub" claim identity-service issues for these people.
INSERT IGNORE INTO user_projection (user_id, full_name, status) VALUES
    ('dev-admin-1', 'Dev Admin', 'ACTIVE'),
    ('dev-trainer-1', 'Dev Trainer', 'ACTIVE'),
    ('dev-learner-1', 'Dev Learner', 'ACTIVE');
INSERT IGNORE INTO user_projection_roles (user_id, role_name) VALUES
    ('dev-admin-1', 'ADMIN'), ('dev-trainer-1', 'TRAINER'), ('dev-learner-1', 'LEARNER');
INSERT IGNORE INTO course_projection (course_id, title, trainer_id, status) VALUES
    ('dev-course-1', 'Intro to Java', 'dev-trainer-1', 'PUBLISHED');
INSERT IGNORE INTO enrolment_projection (enrolment_id, learner_id, course_id, status, completion_percent) VALUES
    ('dev-enrol-1', 'dev-learner-1', 'dev-course-1', 'CONFIRMED', 40);
INSERT IGNORE INTO review_projection (review_id, course_id, learner_id, rating, moderation_status) VALUES
    ('dev-review-1', 'dev-course-1', 'dev-learner-1', 5, 'APPROVED');
INSERT IGNORE INTO attempt_projection (attempt_id, learner_id, course_id, passed) VALUES
    ('dev-attempt-1', 'dev-learner-1', 'dev-course-1', 1);
INSERT IGNORE INTO notifications (notification_id, recipient_id, type, title, message, status, reference_type, reference_id) VALUES
    (1001, 'dev-learner-1', 'ENROLLED', 'Enrollment confirmed', 'You are now enrolled in Intro to Java.', 'UNREAD', 'COURSE', 'dev-course-1'),
    (1002, 'dev-learner-1', 'ASSESSMENT_PASSED', 'Assessment passed', 'You passed "Quiz 1" with a score of 90.', 'READ', 'ATTEMPT', 'dev-attempt-1'),
    (1003, 'dev-trainer-1', 'NEW_ENROLLMENT', 'New enrollment', 'A learner enrolled in Intro to Java.', 'UNREAD', 'COURSE', 'dev-course-1'),
    (1004, 'dev-admin-1', 'COURSE_PUBLISHED', 'Course published', '"Intro to Java" was published.', 'UNREAD', 'COURSE', 'dev-course-1');
