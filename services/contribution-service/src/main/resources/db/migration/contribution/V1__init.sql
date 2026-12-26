-- contribution-service tables (LLD 23.3), first part: contributions, versions, evidence and the project read model.
-- Attestations, disputes, integrity flags and the other read models follow in later migrations.
-- The platform's outbox and inbox tables come from platform-events (V0_0_1).

create table contribution (
    id              uuid primary key,
    contributor_id  uuid        not null,
    project_id      uuid        not null,
    milestone_id    uuid,
    type            varchar(30) not null,
    current_version integer     not null,
    level           smallint    not null default 0 check (level between 0 and 3),
    status          varchar(20) not null,
    visibility      varchar(20) not null default 'PROJECT',
    submitted_at    timestamptz not null,
    verified_at     timestamptz,
    created_at      timestamptz not null,
    updated_at      timestamptz not null,
    version         bigint      not null default 0
);
create index contribution_contributor on contribution (contributor_id, status, id);
create index contribution_project on contribution (project_id, status, id);
create index contribution_submitted on contribution (contributor_id, submitted_at);

-- immutable once written
create table contribution_version (
    contribution_id uuid         not null references contribution (id),
    number          integer      not null,
    title           varchar(200) not null,
    scope           text         not null,
    outcome         text,
    started_on      date,
    ended_on        date,
    created_by      uuid         not null,
    created_at      timestamptz  not null,
    primary key (contribution_id, number)
);

create table contribution_version_skill (
    contribution_id uuid    not null,
    number          integer not null,
    position        integer not null,
    skill_id        uuid    not null,
    primary key (contribution_id, number, position),
    foreign key (contribution_id, number) references contribution_version (contribution_id, number)
);
create index contribution_version_skill_skill on contribution_version_skill (skill_id);

create table evidence (
    id               uuid primary key,
    contribution_id  uuid        not null references contribution (id),
    version_number   integer     not null,
    kind             varchar(20) not null,
    external_ref     varchar(200),
    url              text,
    repository_id    uuid,
    matched_account  varchar(200),
    machine_verified boolean     not null default false,
    fetched_at       timestamptz,
    created_at       timestamptz not null
);
create index evidence_contribution on evidence (contribution_id, id);

-- read model from project-service (ProjectStateChanged, ProjectMemberAdded, ProjectMemberRemoved)
create table project_ref (
    project_id      uuid primary key,
    organisation_id uuid,
    state           varchar(20) not null,
    updated_at      timestamptz not null
);

create table project_member_ref (
    project_id uuid        not null,
    person_id  uuid        not null,
    role       varchar(20) not null,
    active     boolean     not null,
    updated_at timestamptz not null,
    primary key (project_id, person_id)
);
create index project_member_ref_person on project_member_ref (person_id) where active;

create table idempotency_key (
    id         varchar(64) primary key,
    result_id  uuid        not null,
    created_at timestamptz not null
);
create index idempotency_key_created on idempotency_key (created_at);
