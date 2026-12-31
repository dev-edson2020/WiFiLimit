-- Lab only. Never recycle codes within the lifetime of the disposable DB.
alter table family_private.invites add column short_tag bytea unique check (octet_length(short_tag)=32);

-- A DB-owned rolling budget is shared by all API processes. Fixed-size state,
-- no raw codes or account identifiers, and failed guesses spend the budget.
create table family_private.short_code_budget (
  singleton boolean primary key default true check (singleton),
  attempts timestamptz[] not null default '{}' check (cardinality(attempts)<=30)
);
insert into family_private.short_code_budget(singleton) values (true);
revoke all on family_private.short_code_budget from public, anon, authenticated;
grant select,update on family_private.short_code_budget to family_backend;

create function family_private.claim_short(p_device uuid,p_tag bytea) returns text
language plpgsql security invoker set search_path='' as $$
declare i family_private.invites%rowtype;
        v_attempts timestamptz[];
        v_now timestamptz;
begin
  if p_tag is null or octet_length(p_tag)<>32 or not exists
     (select 1 from family_private.devices where uid=p_device) then
    return 'not_claimed';
  end if;
  select attempts into v_attempts from family_private.short_code_budget where singleton for update;
  if not found then return 'unavailable'; end if;
  v_now := clock_timestamp();
  select coalesce(array_agg(t order by t),'{}'::timestamptz[]) into v_attempts
    from unnest(v_attempts) as item(t) where t>v_now-interval '5 minutes';
  if cardinality(v_attempts)>=30 then return 'rate_limit'; end if;
  update family_private.short_code_budget set attempts=array_append(v_attempts,v_now) where singleton;
  select * into i from family_private.invites where short_tag=p_tag;
  -- The existing device budget remains shared with wrong QR-token claims.
  if family_private.claim_invite(i.id,p_device,coalesce(i.digest,p_tag),true) then
    return 'claimed';
  end if;
  return 'not_claimed';
end $$;
revoke all on function family_private.claim_short(uuid,bytea) from public;
grant execute on function family_private.claim_short(uuid,bytea) to family_backend;
