-- dev sample data

insert ignore into course_title (course_id, title) values
    (1, 'Java Basics'), (2, 'Spring Boot Microservices'), (3, 'Docker and Kubernetes'), (4, 'SQL for Analysts');

-- learners who finished course 1
insert ignore into eligibility_projection (enrollment_id, learner_id, course_id) values
    (301, '00000000-0000-0000-0000-0000000000c9', 1), (302, '00000000-0000-0000-0000-0000000000ca', 1), (303, '00000000-0000-0000-0000-0000000000cb', 1), (304, '00000000-0000-0000-0000-0000000000cc', 1), (305, '00000000-0000-0000-0000-0000000000cd', 1), (310, '00000000-0000-0000-0000-0000000000d2', 1);

insert ignore into review (id, enrollment_id, learner_id, learner_name, course_id, rating, comment, status, created_at, updated_at, version) values
    (1, 301, '00000000-0000-0000-0000-0000000000c9', 'Ana Lopez', 1, 5, 'Clear and well paced.', 'APPROVED', utc_timestamp(6) - interval 10 day, utc_timestamp(6) - interval 9 day, 0),
    (2, 302, '00000000-0000-0000-0000-0000000000ca', 'Ben Carter', 1, 4, 'Good exercises.', 'APPROVED', utc_timestamp(6) - interval 8 day, utc_timestamp(6) - interval 7 day, 0),
    (3, 303, '00000000-0000-0000-0000-0000000000cb', 'Chen Wei', 1, 4, null, 'APPROVED', utc_timestamp(6) - interval 6 day, utc_timestamp(6) - interval 5 day, 0),
    (4, 304, '00000000-0000-0000-0000-0000000000cc', 'Dana Ross', 1, 2, 'Too fast for me.', 'PENDING', utc_timestamp(6) - interval 1 day, utc_timestamp(6) - interval 1 day, 0);
