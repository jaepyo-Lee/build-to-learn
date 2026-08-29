create table if not exists experiment_log (
    id bigint auto_increment primary key,
    request_id varchar(36) not null,
    phase varchar(50) not null,
    created_at timestamp(6) not null default current_timestamp(6)
);
