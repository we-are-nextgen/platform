-- trust-safety-service (LLD 23.7, contract #52): one moderation queue, sanctions and appeals, reports and the
-- GitHub identity check. "case" is a reserved word, so the table is moderation_case.
create table moderation_case (
    id           uuid primary key,
    kind         text        not null,
    status       text        not null,
    priority     text        not null,
    subject_type text        not null,
    subject_id   uuid        not null,
    details      jsonb       not null default '{}'::jsonb,
    assignee_id  uuid,
    outcome      text,
    reason       text,
    resolved_by  uuid,
    opened_at    timestamptz not null,
    resolved_at  timestamptz,
    version      bigint      not null
);
create index moderation_case_queue on moderation_case (status, priority, id);
create index moderation_case_subject on moderation_case (subject_type, subject_id);

create table case_note (
    id         uuid primary key,
    case_id    uuid        not null references moderation_case (id),
    author_id  uuid,
    text       text        not null,
    created_at timestamptz not null
);
create index case_note_case on case_note (case_id, created_at);

create table sanction (
    id           uuid primary key,
    case_id      uuid        not null references moderation_case (id),
    subject_type text        not null,
    subject_id   uuid        not null,
    type         text        not null,
    reason       text        not null,
    until        timestamptz,
    status       text        not null,
    applied_by   uuid,
    applied_at   timestamptz not null,
    lifted_at    timestamptz,
    lift_reason  text,
    version      bigint      not null
);
create index sanction_subject on sanction (subject_type, subject_id, status);
create index sanction_due on sanction (until) where status = 'ACTIVE' and until is not null;

-- one appeal per sanction
create table appeal (
    id           uuid primary key,
    sanction_id  uuid        not null unique references sanction (id),
    case_id      uuid        not null references moderation_case (id),
    appellant_id uuid,
    statement    text        not null,
    status       text        not null,
    created_at   timestamptz not null,
    decided_at   timestamptz
);

create table report (
    id           uuid primary key,
    case_id      uuid        not null references moderation_case (id),
    reporter_id  uuid,
    subject_type text        not null,
    subject_id   uuid        not null,
    category     text        not null,
    detail       text        not null,
    created_at   timestamptz not null
);
create index report_reporter on report (reporter_id, created_at);

-- one check per person; status, the GitHub account's numeric ID and the adult declaration's date, no documents
create table identity_check (
    id                  uuid primary key,
    person_id           uuid        not null unique,
    external_account_id bigint,
    status              text        not null,
    reasons             text[]      not null,
    adult_declared_at   timestamptz,
    checked_at          timestamptz not null,
    case_id             uuid,
    version             bigint      not null
);

create table idempotency_key (
    id         text primary key,
    result_id  uuid        not null,
    created_at timestamptz not null
);
