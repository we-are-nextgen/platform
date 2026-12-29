-- Public GitHub account signals for identity checks (LLD 23.5). Public data only; removed when the person is erased.
create table account_signals (
  external_account_id bigint primary key,
  login text not null,
  account_created_at timestamptz,
  suspended boolean not null,
  public_repos int not null,
  fetched_at timestamptz not null
);
