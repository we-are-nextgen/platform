-- contribution-service, second part (LLD 23.3): integrity flags, delivered rewards and the read models of the
-- integrity rules, filled from other services' events.

alter table contribution add column reward_delivered boolean not null default false;

create table integrity_flag (
    id              uuid primary key,
    contribution_id uuid        not null references contribution (id),
    kind            varchar(30) not null,
    detail          jsonb,
    status          varchar(20) not null default 'OPEN',
    created_at      timestamptz not null
);
create index integrity_flag_contribution on integrity_flag (contribution_id);
create index integrity_flag_open on integrity_flag (status, id);

-- profile-service: OrganisationChanged (vetting status), MembershipChanged (shared organisations),
-- ConsentChanged (recruiter visibility)
create table organisation_ref (
    organisation_id uuid primary key,
    type            varchar(30),
    status          varchar(20) not null,
    updated_at      timestamptz not null
);

create table organisation_member_ref (
    organisation_id uuid        not null,
    person_id       uuid        not null,
    role            varchar(20) not null,
    status          varchar(20) not null,
    updated_at      timestamptz not null,
    primary key (organisation_id, person_id)
);
create index organisation_member_ref_person on organisation_member_ref (person_id) where status = 'ACTIVE';

create table consent_ref (
    person_id  uuid        not null,
    type       varchar(30) not null,
    granted    boolean     not null,
    changed_at timestamptz not null,
    primary key (person_id, type)
);

-- skill-service: SkillLevelChanged (verifier eligibility)
create table skill_level_ref (
    person_id  uuid        not null,
    skill_id   uuid        not null,
    level      varchar(20) not null,
    updated_at timestamptz not null,
    primary key (person_id, skill_id)
);

-- reward-service: RewardCommitted and RewardCommitmentWithdrawn (funders of a project)
create table funding_ref (
    commitment_id          uuid primary key,
    project_id             uuid        not null,
    reward_offer_id        uuid,
    funder_organisation_id uuid        not null,
    active                 boolean     not null,
    updated_at             timestamptz not null
);
create index funding_ref_project on funding_ref (project_id) where active;

-- trust-safety-service: SanctionApplied and SanctionLifted
create table sanction_ref (
    sanction_id  uuid primary key,
    subject_type varchar(20) not null,
    subject_id   uuid        not null,
    type         varchar(30) not null,
    active       boolean     not null,
    until        timestamptz,
    updated_at   timestamptz not null
);
create index sanction_ref_subject on sanction_ref (subject_id) where active;
