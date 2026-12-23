-- times are stored as UTC
create table category (
    id   bigint       not null auto_increment primary key,
    name varchar(100) not null
);
-- category names ignore case
create unique index uq_category_name on category ((lower(name)));

create table course (
    id           bigint        not null auto_increment primary key,
    title        varchar(200)  not null,
    description  varchar(2000) not null,
    category_id  bigint,
    status       varchar(20)   not null,
    trainer_id   bigint        not null, -- user id from identity service
    trainer_name varchar(200)  not null,
    published_at datetime(6),
    created_at   datetime(6)   not null,
    updated_at   datetime(6)   not null,
    version      bigint        not null,
    constraint fk_course_category foreign key (category_id) references category (id),
    constraint ck_course_status check (status in ('DRAFT', 'PUBLISHED', 'ARCHIVED'))
);
create index ix_course_status_category on course (status, category_id);
create index ix_course_trainer on course (trainer_id);
