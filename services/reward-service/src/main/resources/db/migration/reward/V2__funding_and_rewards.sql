-- reward-service (LLD 23.6). It never holds money: funder codes are stored encrypted and one is assigned per earned
-- reward (D19). Decisions on #45: coverage order, identity hold, one funder per offer, codes encrypted per code.

-- read models from project-service events (#45)
create table project_ref (
    project_id      uuid primary key,
    organisation_id uuid        not null,
    status          text        not null,
    updated_at      timestamptz not null
);

create table reward_offer (
    id                     uuid primary key,
    project_id             uuid    not null,
    organisation_id        uuid    not null,
    milestone_id           uuid,
    type                   text    not null,
    funder_organisation_id uuid    not null,
    quantity               int     not null,
    removed                boolean not null default false
);
create index reward_offer_project on reward_offer (project_id);

create table project_member (
    project_id uuid not null,
    person_id  uuid not null,
    role       text not null,
    primary key (project_id, person_id)
);
create index project_member_person on project_member (person_id);

-- the milestone is copied from the offer: coverage prefers an offer on the contribution's milestone (#45)
create table funding_commitment (
    id                     uuid primary key,
    project_id             uuid        not null,
    reward_offer_id        uuid        not null,
    milestone_id           uuid,
    funder_organisation_id uuid        not null,
    type                   text        not null,
    quantity               int         not null check (quantity > 0),
    method                 text        not null,
    status                 text        not null,
    accepted_by            uuid,
    accepted_at            timestamptz,
    version                bigint      not null,
    created_at             timestamptz not null
);
-- one live commitment per offer; a withdrawn one may be replaced
create unique index funding_commitment_live_offer on funding_commitment (reward_offer_id) where status <> 'WITHDRAWN';
create index funding_commitment_project on funding_commitment (project_id, status);

create table code_pool (
    id                     uuid primary key,
    commitment_id          uuid        not null unique references funding_commitment,
    funder_organisation_id uuid        not null,
    type                   text        not null,
    description            text,
    minimum_usable_days    int         not null default 30,
    low_since              timestamptz,
    created_at             timestamptz not null
);

-- encrypted_value: AES-GCM with a data key per code; wrapped_key: that data key encrypted with the key-encryption key
-- named by key_id. fingerprint: a keyed hash, so a pool refuses the same code twice without storing it readable.
create table reward_code (
    id                 uuid primary key,
    pool_id            uuid        not null references code_pool,
    encrypted_value    bytea       not null,
    wrapped_key        bytea       not null,
    key_id             text        not null,
    fingerprint        bytea       not null,
    value_hint         text,
    expires_at         timestamptz not null,
    state              text        not null default 'AVAILABLE',
    assigned_reward_id uuid,
    created_at         timestamptz not null
);
create unique index reward_code_fingerprint on reward_code (pool_id, fingerprint);
create index available_codes on reward_code (pool_id, expires_at) where state = 'AVAILABLE';
create unique index reward_code_assigned on reward_code (assigned_reward_id) where state = 'ASSIGNED';

-- contribution_id is empty only for codes allocated to bootcamp seats (allocation_id)
create table reward (
    id              uuid primary key,
    contributor_id  uuid        not null,
    contribution_id uuid unique,
    allocation_id   uuid,
    project_id      uuid        not null,
    commitment_id   uuid        not null references funding_commitment,
    type            text        not null,
    method          text        not null,
    state           text        not null,
    hold_reasons    text[]      not null default '{}',
    due_on          date,
    delivered_at    timestamptz,
    revealed_at     timestamptz,
    fulfilled_at    timestamptz,
    problem_case_id uuid,
    version         bigint      not null,
    created_at      timestamptz not null
);
create index reward_contributor on reward (contributor_id, state);
create index reward_commitment on reward (commitment_id, state);

create table reward_event (
    id         uuid primary key,
    reward_id  uuid        not null references reward,
    from_state text,
    to_state   text        not null,
    actor_id   uuid,
    reason     text,
    at         timestamptz not null
);
create index reward_event_reward on reward_event (reward_id, at);

create table identity_status (
    person_id  uuid primary key,
    passed     boolean     not null,
    updated_at timestamptz not null
);

-- Idempotency-Key results, kept 24 hours (LLD 2)
create table idempotency_key (
    id         varchar(64) primary key,
    result_id  uuid        not null,
    created_at timestamptz not null
);
create index idempotency_key_created on idempotency_key (created_at);
