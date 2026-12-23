-- test sample data
insert ignore into course_title (course_id, title) values (1, 'Java Basics');
insert ignore into eligibility_projection (enrollment_id, learner_id, course_id) values (301, '00000000-0000-0000-0000-0000000000c9', 1), (302, '00000000-0000-0000-0000-0000000000ca', 1);
insert ignore into review (id, enrollment_id, learner_id, learner_name, course_id, rating, comment, status, created_at, updated_at, version) values
    (1, 301, '00000000-0000-0000-0000-0000000000c9', 'Test Learner', 1, 4, 'Fine.', 'APPROVED', utc_timestamp(6), utc_timestamp(6), 0);
