-- skill-service (LLD 23.4). Taxonomy written by taxonomy curators; areas and job roles too, with an optional track
-- in wave 1 (decided on #39). Person levels are recomputed from contribution events.

-- one row: the taxonomy version, raised by every change to a skill or an alias
create table taxonomy (
    id           smallint primary key check (id = 1),
    version      int not null,
    published_at timestamptz not null
);
insert into taxonomy (id, version, published_at) values (1, 0, now());

create table skill_area (
    id         uuid primary key,
    track_id   uuid,
    code       text not null unique,
    names      jsonb not null,
    version    bigint not null default 0,
    created_at timestamptz not null
);
create index skill_area_track on skill_area (track_id);

create table skill (
    id               uuid primary key,
    code             text not null unique,
    area_id          uuid not null references skill_area,
    type             text not null,
    names            jsonb not null,
    status           text not null default 'ACTIVE',
    taxonomy_version int not null,
    esco_uri         text,
    sfia_code        text,
    version          bigint not null default 0,
    created_at       timestamptz not null
);
create index skill_area_id on skill (area_id);
create unique index skill_code_ci on skill (lower(code));

-- aliases are unique case-insensitively: alias_key is the lower-case form, alias the form as written
create table skill_alias (
    alias_key text primary key,
    alias     text not null,
    skill_id  uuid not null references skill
);
create index skill_alias_skill on skill_alias (skill_id);

create table job_role (
    id         uuid primary key,
    code       text not null unique,
    track_id   uuid,
    names      jsonb not null,
    version    bigint not null default 0,
    created_at timestamptz not null
);
create index job_role_track on job_role (track_id);

create table job_role_skill (
    job_role_id uuid not null references job_role,
    skill_id    uuid not null references skill,
    position    int not null,
    primary key (job_role_id, skill_id)
);

create table skill_proposal (
    id            uuid primary key,
    proposed_by   uuid not null,
    name          text not null,
    area_id       uuid,
    kind          text not null,
    alias_of      uuid,
    note          text,
    status        text not null,
    decided_by    uuid,
    merged_into   uuid,
    reject_reason text,
    created_at    timestamptz not null,
    decided_at    timestamptz
);
create index skill_proposal_status on skill_proposal (status, id);
create index skill_proposal_by on skill_proposal (proposed_by);

create table person_skill (
    person_id          uuid not null,
    skill_id           uuid not null references skill,
    level              text not null,
    declared           boolean not null,
    verified_count     int not null default 0,
    distinct_verifiers int not null default 0,
    level3_count       int not null default 0,
    mentoring_count    int not null default 0,
    first_evidence_at  timestamptz,
    last_evidence_at   timestamptz,
    dated              boolean not null default false,
    updated_at         timestamptz not null,
    primary key (person_id, skill_id)
);
create index person_skill_dated on person_skill (last_evidence_at) where not dated;

-- one row per contribution that confirmed the skill; counts is false while a reciprocity flag holds it back
create table person_skill_evidence (
    person_id       uuid not null,
    skill_id        uuid not null,
    contribution_id uuid not null,
    verifier_id     uuid not null,
    level           smallint not null,
    type            text not null,
    counts          boolean not null,
    attested_at     timestamptz not null,
    primary key (person_id, skill_id, contribution_id)
);
create index person_skill_evidence_contribution on person_skill_evidence (contribution_id);
create index person_skill_evidence_verifier on person_skill_evidence (verifier_id);

-- PUBLIC_PROFILE consent from profile-service, for GET /api/v1/people/{personId}/skills
create table consent_ref (
    person_id      uuid primary key,
    public_profile boolean not null,
    changed_at     timestamptz not null
);
