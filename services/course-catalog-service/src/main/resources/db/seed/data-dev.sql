-- dev sample data

insert ignore into category (name) values ('Cloud');
insert ignore into category (name) values ('Data');
insert ignore into category (name) values ('Programming');

insert ignore into course (id, title, description, category_id, status, trainer_id, trainer_name, published_at, created_at, updated_at, version)
values (1, 'Java Basics', 'Variables, classes and collections, from zero.', (select id from category where lower(name) = lower('Programming')), 'PUBLISHED', '00000000-0000-0000-0000-000000000065', 'Tina Trainer', utc_timestamp(6) - interval 30 day, utc_timestamp(6) - interval 40 day, utc_timestamp(6) - interval 30 day, 0);
insert ignore into course (id, title, description, category_id, status, trainer_id, trainer_name, published_at, created_at, updated_at, version)
values (2, 'Spring Boot Microservices', 'Build, test and deploy small services.', (select id from category where lower(name) = lower('Programming')), 'PUBLISHED', '00000000-0000-0000-0000-000000000065', 'Tina Trainer', utc_timestamp(6) - interval 30 day, utc_timestamp(6) - interval 40 day, utc_timestamp(6) - interval 30 day, 0);
insert ignore into course (id, title, description, category_id, status, trainer_id, trainer_name, published_at, created_at, updated_at, version)
values (3, 'Docker and Kubernetes', 'Containers from your laptop to a cluster.', (select id from category where lower(name) = lower('Cloud')), 'PUBLISHED', '00000000-0000-0000-0000-000000000066', 'Omar Okafor', utc_timestamp(6) - interval 30 day, utc_timestamp(6) - interval 40 day, utc_timestamp(6) - interval 30 day, 0);
insert ignore into course (id, title, description, category_id, status, trainer_id, trainer_name, published_at, created_at, updated_at, version)
values (4, 'SQL for Analysts', 'Queries, joins and window functions.', (select id from category where lower(name) = lower('Data')), 'PUBLISHED', '00000000-0000-0000-0000-000000000067', 'Priya Shah', utc_timestamp(6) - interval 30 day, utc_timestamp(6) - interval 40 day, utc_timestamp(6) - interval 30 day, 0);
insert ignore into course (id, title, description, category_id, status, trainer_id, trainer_name, published_at, created_at, updated_at, version)
values (5, 'Kafka Deep Dive', 'Topics, partitions and exactly-once.', (select id from category where lower(name) = lower('Data')), 'DRAFT', '00000000-0000-0000-0000-000000000066', 'Omar Okafor', null, utc_timestamp(6) - interval 40 day, utc_timestamp(6) - interval 30 day, 0);

-- matches M4 and M5 sample data
insert ignore into course_enrollment (enrollment_id, course_id, learner_id, status, review_id) values
    (301, 1, '00000000-0000-0000-0000-0000000000c9', 'COMPLETED', 1), (302, 1, '00000000-0000-0000-0000-0000000000ca', 'COMPLETED', 2), (303, 1, '00000000-0000-0000-0000-0000000000cb', 'COMPLETED', 3),
    (304, 1, '00000000-0000-0000-0000-0000000000cc', 'COMPLETED', null), (305, 1, '00000000-0000-0000-0000-0000000000cd', 'COMPLETED', null), (306, 1, '00000000-0000-0000-0000-0000000000ce', 'CONFIRMED', null),
    (307, 1, '00000000-0000-0000-0000-0000000000cf', 'CONFIRMED', null), (308, 3, '00000000-0000-0000-0000-0000000000d0', 'CONFIRMED', null), (309, 4, '00000000-0000-0000-0000-0000000000d1', 'CONFIRMED', null),
    (310, 1, '00000000-0000-0000-0000-0000000000d2', 'COMPLETED', null);

insert ignore into course_rating (course_id, average_rating, review_count, rated_at) values (1, 4.3, 3, utc_timestamp(6) - interval 1 day);
