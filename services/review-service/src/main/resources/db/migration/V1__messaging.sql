-- events waiting for the relay
create table outbox_event (
    id          char(36)     not null primary key,
    seq         bigint       not null auto_increment unique,
    topic       varchar(100) not null,
    message_key varchar(100) not null,
    body        text         not null,
    created_at  datetime(6)  not null default (utc_timestamp(6)),
    sent_at     datetime(6)
);
create index ix_outbox_waiting on outbox_event (sent_at, seq);

-- lock row for the relay
create table outbox_lock (
    id int not null primary key
);
insert into outbox_lock (id) values (1);
