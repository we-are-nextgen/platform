-- project-service tables (LLD 23.2). The platform's outbox and inbox tables come from platform-events (V0_0_1).

create table project (
    id                         uuid primary key,
    organisation_id            uuid         not null,
    owner_id                   uuid         not null,
    title                      varchar(200) not null,
    summary                    varchar(500) not null,
    description                text,
    domain_id                  uuid,
    capacity                   integer      not null check (capacity between 1 and 50),
    payment_terms              text,
    agreement_template_version varchar(200),
    starts_on                  date,
    ends_on                    date,
    status                     varchar(20)  not null,
    paused_from                varchar(20),
    pause_reason               varchar(200),
    suspended                  boolean      not null default false,
    last_activity_at           timestamptz  not null,
    inactivity_warned_at       timestamptz,
    created_at                 timestamptz  not null,
    updated_at                 timestamptz  not null,
    version                    bigint       not null default 0
);
create index project_status on project (status, id);
create index project_organisation on project (organisation_id);
create index project_last_activity on project (last_activity_at) where status in ('OPEN', 'IN_PROGRESS', 'PAUSED');

create table project_skill (
    project_id uuid    not null references project (id) on delete cascade,
    position   integer not null,
    skill_id   uuid    not null,
    primary key (project_id, position)
);
create index project_skill_skill on project_skill (skill_id);

create table milestone (
    id            uuid primary key,
    project_id    uuid         not null references project (id) on delete cascade,
    position      integer      not null,
    title         varchar(200) not null,
    description   text,
    due_on        date,
    weight        integer      not null,
    status        varchar(20)  not null,
    signed_off_by uuid,
    signed_off_at timestamptz
);
create index milestone_project on milestone (project_id, position);

create table reward_offer (
    id                     uuid primary key,
    project_id             uuid        not null references project (id) on delete cascade,
    milestone_id           uuid references milestone (id),
    type                   varchar(20) not null,
    funder_organisation_id uuid        not null,
    approx_value           numeric(12, 2),
    currency               varchar(3),
    quantity               integer     not null,
    status                 varchar(20) not null
);
create index reward_offer_project on reward_offer (project_id);

create table application (
    id          uuid primary key,
    project_id  uuid        not null references project (id) on delete cascade,
    person_id   uuid        not null,
    motivation  text        not null,
    status      varchar(20) not null,
    decided_by  uuid,
    reason      varchar(200),
    created_at  timestamptz not null,
    decided_at  timestamptz,
    reminded_at timestamptz,
    version     bigint      not null default 0
);
-- one open application per person and project (LLD 23.2)
create unique index application_one_open on application (project_id, person_id) where status = 'SUBMITTED';
create index application_project on application (project_id, id);
create index application_person on application (person_id, id);

create table application_skill (
    application_id uuid    not null references application (id) on delete cascade,
    position       integer not null,
    skill_id       uuid    not null,
    primary key (application_id, position)
);

create table project_member (
    id         uuid primary key,
    project_id uuid        not null references project (id) on delete cascade,
    person_id  uuid        not null,
    role       varchar(20) not null,
    joined_at  timestamptz not null,
    left_at    timestamptz
);
create unique index project_member_active on project_member (project_id, person_id) where left_at is null;
create index project_member_person on project_member (person_id) where left_at is null;

create table review_note (
    id                uuid primary key,
    project_id        uuid          not null references project (id) on delete cascade,
    moderator_subject varchar(200)  not null,
    reasons           varchar(2000) not null,
    created_at        timestamptz   not null
);

-- organisation names and statuses from profile-service's OrganisationChanged
create table organisation (
    id         uuid primary key,
    name       varchar(200) not null,
    status     varchar(20)  not null,
    updated_at timestamptz  not null
);

create table idempotency_key (
    id         text primary key,
    result_id  uuid        not null,
    created_at timestamptz not null
);
create index idempotency_key_created on idempotency_key (created_at);
