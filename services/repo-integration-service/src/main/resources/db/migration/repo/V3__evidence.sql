-- Evidence fetching (LLD 23.5). evidence_fetch holds the items waiting to be read from GitHub; evidence_record the
-- last fact read for each item of a linked repository. Neither holds titles or content: private repositories' items
-- are never copied here.
create table evidence_fetch (
  id uuid primary key,
  contribution_id uuid,
  evidence_id uuid,
  project_id uuid,
  -- as the request named it: it may name no linked repository (the fact is then NOT_LINKED)
  linked_repository_id uuid not null,
  kind text not null,
  external_ref text not null,
  status text not null,
  version int not null default 0,
  attempts int not null default 0,
  next_attempt_at timestamptz not null,
  last_error text,
  created_at timestamptz not null,
  updated_at timestamptz not null
);
-- one fetch per evidence item, and one per webhook item; asking again replaces the waiting one
create unique index evidence_fetch_requested on evidence_fetch (evidence_id) where evidence_id is not null;
create unique index evidence_fetch_webhook on evidence_fetch (linked_repository_id, kind, external_ref)
  where evidence_id is null;
create index evidence_fetch_due on evidence_fetch (next_attempt_at) where status = 'PENDING';
create index evidence_fetch_by_contribution on evidence_fetch (contribution_id) where project_id is not null;
create index evidence_fetch_finished on evidence_fetch (updated_at) where status in ('DONE', 'FAILED');

create table evidence_record (
  id uuid primary key,
  linked_repository_id uuid not null references linked_repository,
  kind text not null,
  external_id text not null,
  author_account_id bigint,
  author_login text,
  state text not null,
  url text not null,
  content_hash text,
  fetched_at timestamptz not null,
  unique (linked_repository_id, kind, external_id)
);
