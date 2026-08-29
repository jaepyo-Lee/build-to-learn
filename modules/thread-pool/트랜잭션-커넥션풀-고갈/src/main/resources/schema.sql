create table if not exists experiment_log (
    id bigserial primary key,
    request_id varchar(36) not null,
    phase varchar(50) not null,
    created_at timestamptz not null default current_timestamp
);
