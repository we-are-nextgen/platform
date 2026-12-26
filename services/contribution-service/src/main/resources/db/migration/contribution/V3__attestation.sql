-- contribution-service, third part (LLD 23.3): attestations, disputes and moderator decisions on integrity flags.

create table attestation (
    id                   uuid primary key,
    contribution_id      uuid        not null references contribution (id),
    version_number       int         not null,
    verifier_id          uuid        not null,
    decision             varchar(20) not null,
    level_granted        smallint check (level_granted between 2 and 3),
    comment              text,
    verifier_basis       varchar(30) not null,
    eligibility_snapshot jsonb       not null,
    counts_for_skills    boolean     not null default true,
    active               boolean     not null default true,
    created_at           timestamptz not null
);
create unique index attestation_one_active on attestation (contribution_id) where active;
-- the quarterly quota and the reciprocity rule count ATTEST decisions by verifier and time
create index attestation_by_verifier on attestation (verifier_id, created_at) where decision = 'ATTEST';

create table attestation_skill (
    attestation_id uuid not null references attestation (id),
    position       int  not null,
    skill_id       uuid not null,
    primary key (attestation_id, position)
);

create table dispute (
    id              uuid primary key,
    contribution_id uuid        not null references contribution (id),
    raised_by       uuid        not null,
    reason          text        not null,
    status          varchar(20) not null,
    case_id         uuid,
    resolved_at     timestamptz,
    created_at      timestamptz not null
);
create unique index dispute_one_open on dispute (contribution_id) where status = 'OPEN';

alter table integrity_flag add column attestation_id uuid references attestation (id);
alter table integrity_flag add column resolved_by uuid;
alter table integrity_flag add column resolved_at timestamptz;
alter table integrity_flag add column resolution_comment text;
