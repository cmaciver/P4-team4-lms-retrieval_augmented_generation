-- stage sample data
insert ignore into course_title (course_id, title) values (1, 'Java Basics'), (2, 'Docker and Kubernetes');
insert ignore into eligibility_projection (enrollment_id, learner_id, course_id) values (301, '00000000-0000-0000-0000-0000000000c9', 1), (302, '00000000-0000-0000-0000-0000000000ca', 1);
insert ignore into review (id, enrollment_id, learner_id, learner_name, course_id, rating, comment, status, created_at, updated_at, version) values
    (1, 301, '00000000-0000-0000-0000-0000000000c9', 'Sample Learner A', 1, 5, 'Sample review.', 'APPROVED', utc_timestamp(6), utc_timestamp(6), 0),
    (2, 302, '00000000-0000-0000-0000-0000000000ca', 'Sample Learner B', 1, 3, 'Sample review.', 'PENDING', utc_timestamp(6), utc_timestamp(6), 0);
