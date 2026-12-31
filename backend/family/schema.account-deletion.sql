-- Dedicated closed-test account erasure. Never apply to existing laboratory.
begin;
create table family_private.release_only (
  digest bytea primary key check(octet_length(digest)=32),
  expires_at timestamptz not null
);
alter table family_private.release_only enable row level security;
revoke all on family_private.release_only from public,anon,authenticated;
grant select,insert,delete on family_private.release_only to family_backend;
create policy release_backend on family_private.release_only
  for all to family_backend using(true) with check(true);

-- A minimal short-lived receipt lets an adult retry after a lost response.
create table family_private.deletion_receipts (
  session_digest bytea primary key check(octet_length(session_digest)=32),
  nonce_digest bytea not null check(octet_length(nonce_digest)=32),
  assertion_digest bytea not null check(octet_length(assertion_digest)=32),
  expires_at timestamptz not null
);
alter table family_private.deletion_receipts enable row level security;
revoke all on family_private.deletion_receipts from public,anon,authenticated;
grant select,insert,delete on family_private.deletion_receipts to family_backend;
create policy deletion_receipt_backend on family_private.deletion_receipts
  for all to family_backend using(true) with check(true);

-- A caller chooses the candidate of safe renewal; it must not reuse an erased
-- device's release credential or a parent's deletion receipt.
create function family_private.prevent_reserved_session_digest()
returns trigger language plpgsql security invoker set search_path='' as $$
begin
  if exists(select 1 from family_private.release_only where digest=new.digest)
    or exists(select 1 from family_private.deletion_receipts where session_digest=new.digest)
    then raise exception 'reserved session digest' using errcode='23505'; end if;
  return new;
end $$;
create trigger commercial_reserved_digest before insert or update of digest
  on family_private.commercial_sessions for each row
  execute function family_private.prevent_reserved_session_digest();

create function family_private.purge_session_receipts(p_uids uuid[])
returns void language sql security invoker set search_path='' as $$
  with recursive doomed(digest) as (
    select digest from family_private.commercial_sessions where uid=any(p_uids)
    union
    select r.old_digest from family_private.session_rotation_receipts r join doomed d on r.next_digest=d.digest
  )
  delete from family_private.session_rotation_receipts where old_digest in(select digest from doomed)
    or next_digest in(select digest from doomed)
$$;
revoke all on function family_private.prevent_reserved_session_digest(),family_private.purge_session_receipts(uuid[]) from public,anon,authenticated;
grant execute on function family_private.prevent_reserved_session_digest(),family_private.purge_session_receipts(uuid[]) to family_backend;

-- Deletion challenge is purpose-specific and bound to the exact active
-- adult session. A normal sign-in nonce cannot authorize erasure.
create table family_private.deletion_challenges (
  digest bytea primary key check(octet_length(digest)=32),
  session_digest bytea not null unique check(octet_length(session_digest)=32),
  expires_at timestamptz not null
);
alter table family_private.deletion_challenges enable row level security;
revoke all on family_private.deletion_challenges from public,anon,authenticated;
grant select,insert,update,delete on family_private.deletion_challenges to family_backend;
create policy deletion_challenge_backend on family_private.deletion_challenges
  for all to family_backend using(true) with check(true);

create function family_private.issue_deletion_challenge(p_session bytea,p_nonce bytea)
returns boolean language plpgsql security invoker set search_path='' as $$
begin
  if p_session is null or octet_length(p_session)<>32 or p_nonce is null or octet_length(p_nonce)<>32
    or not exists(select 1 from family_private.commercial_sessions
      where digest=p_session and kind='parent' and revoked_at is null and expires_at>clock_timestamp())
    then return false; end if;
  -- Match deletion lock order before modifying challenges.
  lock table family_private.commercial_sessions in share row exclusive mode;
  if not exists(select 1 from family_private.commercial_sessions
      where digest=p_session and kind='parent' and revoked_at is null and expires_at>clock_timestamp())
    then return false; end if;
  delete from family_private.deletion_challenges where expires_at<=clock_timestamp();
  delete from family_private.release_only where expires_at<=clock_timestamp();
  delete from family_private.deletion_receipts where expires_at<=clock_timestamp();
  insert into family_private.deletion_challenges(digest,session_digest,expires_at)
    values(p_nonce,p_session,clock_timestamp()+interval '5 minutes')
    on conflict(session_digest) do update set digest=excluded.digest,expires_at=excluded.expires_at;
  return true;
end $$;

-- Rotation/revocation invalidates a purpose-bound challenge rather than
-- transferring it to the new credential.
create function family_private.invalidate_deletion_challenge()
returns trigger language plpgsql security invoker set search_path='' as $$
begin
  if old.digest is distinct from new.digest or new.revoked_at is not null then
    delete from family_private.deletion_challenges where session_digest=old.digest;
  end if;
  return new;
end $$;
create trigger commercial_invalidate_deletion_challenge after update of digest,revoked_at
  on family_private.commercial_sessions for each row
  execute function family_private.invalidate_deletion_challenge();
revoke all on function family_private.invalidate_deletion_challenge() from public,anon,authenticated;
grant execute on function family_private.invalidate_deletion_challenge() to family_backend;

create function family_private.purge_release_only()
returns bigint language plpgsql security invoker set search_path='' as $$
declare n bigint;
begin
  delete from family_private.release_only where expires_at<=clock_timestamp();
  get diagnostics n=row_count;
  return n;
end $$;

create function family_private.release_only_valid(p_digest bytea)
returns boolean language sql security invoker set search_path='' as $$
  select exists(select 1 from family_private.release_only
    where digest=p_digest and expires_at>clock_timestamp())
$$;

-- Atomically erase only the authenticated responsible adult's family.
-- The caller does not supply an arbitrary parent UUID. A second Google
-- assertion with a fresh nonce must match the active session's subject.
create function family_private.delete_commercial_parent(p_session bytea,p_sub text,p_nonce bytea,p_assertion bytea)
returns boolean language plpgsql security invoker set search_path='' as $$
declare parent_id uuid; candidates uuid[]; v_now timestamptz;
begin
  if p_session is null or octet_length(p_session)<>32 or p_nonce is null
    or octet_length(p_nonce)<>32 or p_sub is null or p_assertion is null or octet_length(p_assertion)<>32 then return false; end if;

  -- Closed-test isolation: serialize writes touching graph and sessions.
  -- Transactional rollback on lock timeout/deadlock; never partially delete.
  -- A commercial-scale implementation requires load validation.
  lock table family_private.account_roles, family_private.parents,
    family_private.child_profiles, family_private.devices, family_private.invites,
    public.family_links, family_private.google_parent_accounts,
    family_private.google_challenges, family_private.commercial_sessions, family_private.session_rotation_receipts,
    family_private.deletion_challenges, family_private.release_only, family_private.deletion_receipts
    in share row exclusive mode;
  v_now:=clock_timestamp();
  delete from family_private.deletion_receipts where expires_at<=v_now;
  -- Idempotent confirmation of the exact completed request, not a new delete.
  if exists(select 1 from family_private.deletion_receipts
    where session_digest=p_session and nonce_digest=p_nonce and assertion_digest=p_assertion and expires_at>v_now) then return true; end if;
  select s.uid into parent_id
    from family_private.commercial_sessions s
    join family_private.google_parent_accounts a on a.parent_uid=s.uid
    where s.digest=p_session and s.kind='parent' and s.revoked_at is null
      and s.expires_at>v_now and a.google_sub=p_sub;
  if not found then return false; end if;
  delete from family_private.deletion_challenges
    where digest=p_nonce and session_digest=p_session and expires_at>v_now;
  if not found then return false; end if;

  select coalesce(array_agg(distinct v.uid),'{}'::uuid[]) into candidates
  from (
    select device_uid as uid from public.family_links where parent_uid=parent_id
    union select device_uid from family_private.invites where parent_uid=parent_id
  ) v where v.uid is not null;

  -- Cascades remove policies, latest usage status and daily grants.
  delete from public.family_links where parent_uid=parent_id;
  delete from family_private.invites where parent_uid=parent_id;
  delete from family_private.child_profiles where parent_uid=parent_id;
  delete from family_private.google_parent_accounts where parent_uid=parent_id;
  delete from family_private.deletion_challenges where session_digest in
    (select digest from family_private.commercial_sessions where uid=parent_id and kind='parent');
  perform family_private.purge_session_receipts(array[parent_id]);
  delete from family_private.commercial_sessions where uid=parent_id and kind='parent';
  delete from family_private.parents where uid=parent_id;
  delete from family_private.account_roles where uid=parent_id and kind='parent';

  -- Another family's relationship must never be erased. Keep independently
  -- referenced devices. Only orphaned device accounts are removed.
  select coalesce(array_agg(d.uid),'{}'::uuid[]) into candidates
  from family_private.devices d where d.uid=any(candidates)
    and not exists(select 1 from public.family_links l where l.device_uid=d.uid)
    and not exists(select 1 from family_private.invites i where i.device_uid=d.uid);

  -- Minimal temporary digest, no family ID, child ID, names, IP, policy or
  -- usage. The credential can only request an empty GET /v1/links response.
  perform family_private.purge_release_only();
  insert into family_private.release_only(digest,expires_at)
    select digest,least(expires_at,v_now+interval '24 hours')
    from family_private.commercial_sessions
    where uid=any(candidates) and kind='device' and revoked_at is null and expires_at>v_now
    on conflict(digest) do nothing;
  perform family_private.purge_session_receipts(candidates);
  delete from family_private.commercial_sessions where uid=any(candidates) and kind='device';
  delete from family_private.devices where uid=any(candidates);
  delete from family_private.account_roles where uid=any(candidates) and kind='device';
  insert into family_private.deletion_receipts(session_digest,nonce_digest,assertion_digest,expires_at)
    values(p_session,p_nonce,p_assertion,v_now+interval '5 minutes');
  return true;
end $$;
-- Recover after an interrupted confirmation or process death without keeping
-- a Google ID token on disk. Only the exact old session/challenge pair knows
-- the receipt. If still active, cancel that challenge atomically, so a delayed
-- original deletion request cannot commit after "active" is returned.
create function family_private.resolve_account_deletion(p_session bytea,p_nonce bytea)
returns text language plpgsql security invoker set search_path='' as $$
declare v_now timestamptz;
begin
  if p_session is null or octet_length(p_session)<>32 or p_nonce is null or octet_length(p_nonce)<>32
    then return 'unknown'; end if;
  lock table family_private.commercial_sessions, family_private.deletion_challenges, family_private.deletion_receipts
    in share row exclusive mode;
  v_now:=clock_timestamp();
  if exists(select 1 from family_private.deletion_receipts
    where session_digest=p_session and nonce_digest=p_nonce and expires_at>v_now) then return 'deleted'; end if;
  if exists(select 1 from family_private.commercial_sessions
    where digest=p_session and kind='parent' and revoked_at is null and expires_at>v_now) then
    delete from family_private.deletion_challenges where session_digest=p_session and digest=p_nonce;
    return 'active';
  end if;
  return 'unknown';
end $$;

create function family_private.prune_deletion_artifacts()
returns void language plpgsql security invoker set search_path='' as $$
begin
  delete from family_private.deletion_challenges where expires_at<=clock_timestamp();
  delete from family_private.release_only where expires_at<=clock_timestamp();
  delete from family_private.deletion_receipts where expires_at<=clock_timestamp();
end $$;
revoke all on function family_private.resolve_account_deletion(bytea,bytea),family_private.prune_deletion_artifacts() from public,anon,authenticated;
grant execute on function family_private.resolve_account_deletion(bytea,bytea),family_private.prune_deletion_artifacts() to family_backend;

revoke all on function family_private.issue_deletion_challenge(bytea,bytea), family_private.purge_release_only(),
 family_private.release_only_valid(bytea),
 family_private.delete_commercial_parent(bytea,text,bytea,bytea) from public,anon,authenticated;
grant execute on function family_private.issue_deletion_challenge(bytea,bytea), family_private.purge_release_only(),
 family_private.release_only_valid(bytea),
 family_private.delete_commercial_parent(bytea,text,bytea,bytea) to family_backend;
commit;
