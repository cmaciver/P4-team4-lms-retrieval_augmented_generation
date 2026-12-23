-- user ids are identity service UUIDs now
-- old numbers become 00000000-0000-0000-0000-<hex>
alter table course modify trainer_id char(36) not null;
update course set trainer_id = concat('00000000-0000-0000-0000-', lpad(lower(hex(cast(trainer_id as unsigned))), 12, '0'))
where trainer_id not like '%-%';

alter table course_enrollment modify learner_id char(36) not null;
update course_enrollment set learner_id = concat('00000000-0000-0000-0000-', lpad(lower(hex(cast(learner_id as unsigned))), 12, '0'))
where learner_id not like '%-%';
