-- finished courses from M4 events
create table eligibility_projection (
    enrollment_id bigint not null primary key,
    learner_id   bigint not null,
    course_id    bigint not null
);
-- also used for course locks
create index ix_eligibility_course on eligibility_projection (course_id);

-- course titles from M2 events
create table course_title (
    course_id bigint       not null primary key,
    title     varchar(200) not null
);

create table review (
    id                bigint       not null auto_increment primary key,
    enrollment_id      bigint       not null,
    learner_id        bigint       not null,
    learner_name      varchar(200) not null,
    course_id         bigint       not null,
    rating            int          not null,
    comment           varchar(2000),
    status            varchar(20)  not null,
    moderation_reason varchar(500),
    deleted_at        datetime(6), -- soft delete
    created_at        datetime(6)  not null,
    updated_at        datetime(6)  not null,
    version           bigint       not null,
    -- one live review per enrollment
    live_enrollment_id bigint as (case when deleted_at is null then enrollment_id end) stored,
    constraint fk_review_enrollment foreign key (enrollment_id) references eligibility_projection (enrollment_id),
    constraint ck_review_rating check (rating between 1 and 5),
    constraint ck_review_status check (status in ('PENDING', 'APPROVED', 'REJECTED')),
    constraint uq_review_enrollment unique (live_enrollment_id)
);
create index ix_review_course on review (course_id, status, deleted_at);
