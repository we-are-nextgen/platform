-- Recruiter contact requests and blocks (LLD 23.1, D16).

create table contact_request (
    id              uuid primary key,
    recruiter_id    uuid        not null references person (id),
    organisation_id uuid        not null references organisation (id),
    person_id       uuid        not null references person (id),
    message         text        not null,
    status          text        not null,
    released_email  text,
    released_links  jsonb,
    decided_at      timestamptz,
    expires_at      timestamptz not null,
    version         bigint      not null,
    created_at      timestamptz not null
);
create unique index contact_request_one_pending on contact_request (recruiter_id, person_id) where status = 'PENDING';
create index contact_request_person on contact_request (person_id, id);
create index contact_request_recruiter on contact_request (recruiter_id, created_at);
create index contact_request_expiry on contact_request (expires_at) where status = 'PENDING';

create table block (
    id                      uuid primary key,
    blocker_id              uuid        not null references person (id),
    blocked_person_id       uuid,
    blocked_organisation_id uuid,
    created_at              timestamptz not null,
    check (num_nonnulls(blocked_person_id, blocked_organisation_id) = 1)
);
create unique index block_person on block (blocker_id, blocked_person_id) where blocked_person_id is not null;
create unique index block_organisation on block (blocker_id, blocked_organisation_id) where blocked_organisation_id is not null;
