-- profile-service tables (LLD 23.1). Contact requests and blocks follow in V2.

create table person (
    id                   uuid primary key,
    keycloak_subject     text         not null unique,
    display_name         text         not null,
    headline             text,
    bio                  text,
    country              text,
    city                 text,
    photo_url            text,
    locale               text         not null default 'en',
    time_zone            text         not null default 'Europe/Amsterdam',
    persona              text         not null,
    domain_id            uuid,
    adult_declared_at    timestamptz,
    terms_version        text,
    terms_accepted_at    timestamptz,
    status               text         not null default 'ACTIVE',
    profile_completed_at timestamptz,
    version              bigint       not null,
    created_at           timestamptz  not null,
    updated_at           timestamptz  not null
);

create table person_job_role (
    person_id   uuid not null references person (id),
    job_role_id uuid not null,
    primary key (person_id, job_role_id)
);

-- append-only: the latest row per person and type counts
create table consent (
    id         uuid primary key,
    person_id  uuid        not null references person (id),
    type       text        not null,
    granted    boolean     not null,
    changed_at timestamptz not null
);
create index consent_person_type on consent (person_id, type, changed_at desc);

create table organisation (
    id                  uuid primary key,
    name                text        not null,
    type                text        not null,
    registration_number text,
    country             text,
    website             text,
    description         text,
    status              text        not null,
    vetted_at           timestamptz,
    version             bigint      not null,
    created_at          timestamptz not null,
    updated_at          timestamptz not null
);

create table membership (
    id              uuid primary key,
    organisation_id uuid        not null references organisation (id),
    person_id       uuid,
    invited_email   text,
    role            text        not null,
    status          text        not null,
    invited_by      uuid,
    created_at      timestamptz not null,
    check (person_id is not null or invited_email is not null)
);
-- one open membership per person and organisation (removed ones stay as history)
create unique index membership_open_person on membership (organisation_id, person_id)
    where status in ('INVITED', 'ACTIVE') and person_id is not null;
create index membership_person on membership (person_id, id);

-- append-only (D17)
create table access_level_grant (
    id              uuid primary key,
    organisation_id uuid        not null references organisation (id),
    level           text        not null,
    source          text        not null,
    granted_by      uuid        not null,
    reason          text        not null,
    valid_from      timestamptz not null,
    valid_until     timestamptz
);
create index access_level_grant_org on access_level_grant (organisation_id, id);

create table idempotency_key (
    id         text primary key,
    result_id  uuid        not null,
    created_at timestamptz not null
);
create index idempotency_key_created on idempotency_key (created_at);
