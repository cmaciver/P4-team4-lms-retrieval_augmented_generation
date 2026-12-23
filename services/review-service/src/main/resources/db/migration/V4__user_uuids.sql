-- user ids are identity service UUIDs now
-- old numbers become 00000000-0000-0000-0000-<hex>
alter table eligibility_projection modify learner_id char(36) not null;
update eligibility_projection set learner_id = concat('00000000-0000-0000-0000-', lpad(lower(hex(cast(learner_id as unsigned))), 12, '0'))
where learner_id not like '%-%';

alter table review modify learner_id char(36) not null;
update review set learner_id = concat('00000000-0000-0000-0000-', lpad(lower(hex(cast(learner_id as unsigned))), 12, '0'))
where learner_id not like '%-%';
