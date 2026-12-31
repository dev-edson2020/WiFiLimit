-- Opt-in safe renewal for the isolated family authentication service.
-- Apply to a new dedicated test database; never to the existing laboratory.
begin;
create table family_private.session_rotation_receipts (
  old_digest bytea primary key check(octet_length(old_digest)=32),
  next_digest bytea not null unique check(octet_length(next_digest)=32),
  expires_at timestamptz not null,
  check(old_digest<>next_digest)
);
alter table family_private.session_rotation_receipts enable row level security;
revoke all on family_private.session_rotation_receipts from public,anon,authenticated;
grant select,insert,delete on family_private.session_rotation_receipts to family_backend;
create policy session_rotation_backend on family_private.session_rotation_receipts
  for all to family_backend using(true) with check(true);

create function family_private.renew_session_safe(p_old bytea,p_next bytea)
returns table(role text,session_expires timestamptz) language plpgsql security invoker set search_path='' as $$
declare v_now timestamptz; v_kind text; v_exp timestamptz;
begin
  if p_old is null or p_next is null or octet_length(p_old)<>32 or octet_length(p_next)<>32 or p_old=p_next then return; end if;
  -- Conservative serialization with existing rotation and deletion.
  lock table family_private.commercial_sessions,family_private.session_rotation_receipts in share row exclusive mode;
  v_now:=clock_timestamp();
  delete from family_private.session_rotation_receipts where expires_at<=v_now;
  -- Exact pair can recover a response only while candidate is still active.
  -- Never extend expiry on retry; never authenticate the old credential.
  select s.kind,s.expires_at into v_kind,v_exp
    from family_private.session_rotation_receipts r
    join family_private.commercial_sessions s on s.digest=r.next_digest
    where r.old_digest=p_old and r.next_digest=p_next and r.expires_at>v_now
      and s.revoked_at is null and s.expires_at>v_now;
  if found then return query select v_kind,v_exp; return; end if;
  if exists(select 1 from family_private.session_rotation_receipts where old_digest=p_old or old_digest=p_next or next_digest=p_next)
      or exists(select 1 from family_private.commercial_sessions where digest=p_next) then return; end if;
  update family_private.commercial_sessions s set digest=p_next, expires_at=v_now+interval '30 days'
    where s.digest=p_old and s.revoked_at is null and s.expires_at>v_now
    returning s.kind,s.expires_at into v_kind,v_exp;
  if not found then return; end if;
  insert into family_private.session_rotation_receipts(old_digest,next_digest,expires_at)
    values(p_old,p_next,v_now+interval '5 minutes');
  return query select v_kind,v_exp;
end $$;
revoke all on function family_private.renew_session_safe(bytea,bytea) from public,anon,authenticated;
grant execute on function family_private.renew_session_safe(bytea,bytea) to family_backend;
commit;
