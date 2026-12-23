-- test sample data

insert ignore into category (name) values ('Data');
insert ignore into category (name) values ('Programming');

insert ignore into course (id, title, description, category_id, status, trainer_id, trainer_name, published_at, created_at, updated_at, version)
values (1, 'Java Basics', 'Variables, classes and collections, from zero.', (select id from category where lower(name) = lower('Programming')), 'PUBLISHED', '00000000-0000-0000-0000-000000000065', 'Tina Trainer', utc_timestamp(6) - interval 30 day, utc_timestamp(6) - interval 40 day, utc_timestamp(6) - interval 30 day, 0);
insert ignore into course (id, title, description, category_id, status, trainer_id, trainer_name, published_at, created_at, updated_at, version)
values (2, 'Kafka Deep Dive', 'Topics, partitions and exactly-once.', (select id from category where lower(name) = lower('Data')), 'DRAFT', '00000000-0000-0000-0000-000000000065', 'Tina Trainer', null, utc_timestamp(6) - interval 40 day, utc_timestamp(6) - interval 30 day, 0);
