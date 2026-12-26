-- Linked repositories (LLD 23.5). One row per installation and repository; a repository is LINKED to one project at
-- a time.
create table linked_repository (
  id uuid primary key,
  installation_id uuid not null references installation,
  project_id uuid not null,
  external_repo_id bigint not null,
  full_name text not null,
  default_branch text,
  private boolean not null,
  public_evidence boolean not null default false,
  status text not null,
  created_at timestamptz not null,
  updated_at timestamptz not null,
  unique (installation_id, external_repo_id)
);
create unique index one_project_per_repo on linked_repository (external_repo_id) where status = 'LINKED';
create index linked_repository_by_project on linked_repository (project_id, id);

-- The organisation of a project is known from its first member event, before any state change arrives.
alter table project_member add column organisation_id uuid;
