-- repo-integration-service tables (LLD 23.5). The platform's outbox and inbox tables come from platform-events (V0_0_1).

-- GitHub App installations. installed_by_account_id is the GitHub account that created the installation: only that
-- person, through a linked account, can see the installation while it is unclaimed and claim it.
create table installation (
  id uuid primary key,
  provider text not null,
  external_installation_id bigint not null,
  account_login text not null,
  account_type text not null,
  installed_by_account_id bigint,
  organisation_id uuid,
  status text not null,
  created_at timestamptz not null,
  updated_at timestamptz not null,
  unique (provider, external_installation_id)
);
create index installation_by_organisation on installation (organisation_id, id);
create index installation_unclaimed on installation (installed_by_account_id, id) where organisation_id is null;

-- Deliveries, deduplicated by GitHub's delivery ID. Payloads are dropped after the retention period; rows stay.
create table webhook_delivery (
  delivery_id text primary key,
  event text not null,
  action text,
  payload jsonb,
  received_at timestamptz not null,
  processed_at timestamptz,
  outcome text,
  attempts int not null default 0,
  next_attempt_at timestamptz,
  last_error text
);
create index webhook_delivery_waiting on webhook_delivery (received_at) where processed_at is null;

-- Copies kept from events.
create table organisation_ref (
  organisation_id uuid primary key,
  status text not null,
  updated_at timestamptz not null
);

create table project_ref (
  project_id uuid primary key,
  organisation_id uuid,
  state text not null,
  state_changed_at timestamptz not null
);

create table project_member (
  project_id uuid not null,
  person_id uuid not null,
  role text not null,
  primary key (project_id, person_id)
);
