-- Outbox and inbox tables from platform-events (LLD 6, D3). Created in the service's own schema.
-- Versions 0.0.x are reserved for platform tables; service migrations start at V1.

create table outbox (
    id           uuid primary key,
    type         varchar(200)  not null,
    subject      varchar(200),
    envelope     text          not null,
    created_at   timestamptz   not null,
    published_at timestamptz,
    attempts     integer       not null default 0,
    last_error   varchar(1000)
);
create index outbox_unpublished on outbox (created_at) where published_at is null;
create index outbox_published on outbox (published_at) where published_at is not null;

create table inbox (
    event_id     uuid          not null,
    consumer     varchar(100)  not null,
    type         varchar(200)  not null,
    processed_at timestamptz   not null,
    primary key (event_id, consumer)
);
create index inbox_processed on inbox (processed_at);
