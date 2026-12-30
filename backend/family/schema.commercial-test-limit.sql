-- Closed OAuth test only, a fresh dedicated database. No IPs or identifiers.
begin;
create table family_private.commercial_test_budget (
  bucket text primary key check(bucket in ('auth','family')),
  window_start timestamptz not null,
  used integer not null check(used between 1 and 240)
);
alter table family_private.commercial_test_budget enable row level security;
revoke all on family_private.commercial_test_budget from public,anon,authenticated,service_role;
grant select,insert,update on family_private.commercial_test_budget to family_backend;
create policy commercial_test_budget_backend on family_private.commercial_test_budget
  for all to family_backend using(true) with check(true);

-- One atomic UPSERT per class, shared by all instances. A global cap is
-- appropriate for the closed one-family test, not a production abuse policy.
create function family_private.consume_commercial_test_budget(p_bucket text)
returns boolean language plpgsql security invoker set search_path='' as $$
declare v_now timestamptz:=date_trunc('minute',clock_timestamp());
  v_cap integer; v_used integer;
begin
  v_cap:=case p_bucket when 'auth' then 24 when 'family' then 240 else null end;
  if v_cap is null then return false; end if;
  insert into family_private.commercial_test_budget as budget(bucket,window_start,used)
    values(p_bucket,v_now,1)
    on conflict(bucket) do update set
      window_start=excluded.window_start,
      used=case when budget.window_start<excluded.window_start then 1 else budget.used+1 end
    where budget.window_start<excluded.window_start
      or (budget.window_start=excluded.window_start and budget.used<v_cap)
    returning used into v_used;
  return v_used is not null;
end $$;
revoke all on function family_private.consume_commercial_test_budget(text) from public,anon,authenticated,service_role;
grant execute on function family_private.consume_commercial_test_budget(text) to family_backend;
commit;
