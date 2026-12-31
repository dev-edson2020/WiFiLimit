-- Disposable commercial QA only. NOT included in any hosted provisioning path.
-- Verify Google signature/issuer/audience, purpose-bound fresh nonce and recent
-- reauthentication before invoking the function in a future production adapter.
begin;
create table family_private.qa_release_only (
  digest bytea primary key check(octet_length(digest)=32),
  expires_at timestamptz not null
);
alter table family_private.qa_release_only enable row level security;
revoke all on family_private.qa_release_only from public,anon,authenticated;
grant select,insert,delete on family_private.qa_release_only to family_backend;
create policy qa_release_backend on family_private.qa_release_only
  for all to family_backend using(true) with check(true);

-- Deletion challenge is purpose-specific and bound to the exact active
-- adult session. A normal sign-in nonce cannot authorize erasure.
create table family_private.qa_deletion_challenges (
  digest bytea primary key check(octet_length(digest)=32),
  session_digest bytea not null unique check(octet_length(session_digest)=32),
  expires_at timestamptz not null
);
alter table family_private.qa_deletion_challenges enable row level security;
revoke all on family_private.qa_deletion_challenges from public,anon,authenticated;
grant select,insert,update,delete on family_private.qa_deletion_challenges to family_backend;
create policy qa_deletion_challenge_backend on family_private.qa_deletion_challenges
  for all to family_backend using(true) with check(true);

create function family_private.qa_issue_deletion_challenge(p_session bytea,p_nonce bytea)
returns boolean language plpgsql security invoker set search_path='' as $$
begin
  if p_session is null or octet_length(p_session)<>32 or p_nonce is null or octet_length(p_nonce)<>32
    or not exists(select 1 from family_private.commercial_sessions
      where digest=p_session and kind='parent' and revoked_at is null and expires_at>clock_timestamp())
    then return false; end if;
  delete from family_private.qa_deletion_challenges where expires_at<=clock_timestamp();
  insert into family_private.qa_deletion_challenges(digest,session_digest,expires_at)
    values(p_nonce,p_session,clock_timestamp()+interval '5 minutes')
    on conflict(session_digest) do update set digest=excluded.digest,expires_at=excluded.expires_at;
  return true;
end $$;

create function family_private.qa_purge_release_only()
returns bigint language plpgsql security invoker set search_path='' as $$
declare n bigint;
begin
  delete from family_private.qa_release_only where expires_at<=clock_timestamp();
  get diagnostics n=row_count;
  return n;
end $$;

create function family_private.qa_release_only_valid(p_digest bytea)
returns boolean language sql security invoker set search_path='' as $$
  select exists(select 1 from family_private.qa_release_only
    where digest=p_digest and expires_at>clock_timestamp())
$$;

-- Atomically erase only the authenticated responsible adult's family.
-- The caller does not supply an arbitrary parent UUID. A second Google
-- assertion with a fresh nonce must match the active session's subject.
create function family_private.qa_delete_parent(p_session bytea,p_sub text,p_nonce bytea)
returns boolean language plpgsql security invoker set search_path='' as $$
declare parent_id uuid; candidates uuid[]; v_now timestamptz;
begin
  if p_session is null or octet_length(p_session)<>32 or p_nonce is null
    or octet_length(p_nonce)<>32 or p_sub is null then return false; end if;

  -- Conservative QA transaction isolation: serialize writes touching the
  -- graph, including pairing, rotation and login. Before production,
  -- replace coarse locks with bounded retry/row-lock protocol and load test.
  lock table family_private.account_roles, family_private.parents,
    family_private.child_profiles, family_private.devices, family_private.invites,
    public.family_links, family_private.google_parent_accounts,
    family_private.google_challenges, family_private.commercial_sessions, family_private.qa_deletion_challenges
    in share row exclusive mode;
  v_now:=clock_timestamp();
  select s.uid into parent_id
    from family_private.commercial_sessions s
    join family_private.google_parent_accounts a on a.parent_uid=s.uid
    where s.digest=p_session and s.kind='parent' and s.revoked_at is null
      and s.expires_at>v_now and a.google_sub=p_sub;
  if not found then return false; end if;
  delete from family_private.qa_deletion_challenges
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
  delete from family_private.qa_deletion_challenges where session_digest in
    (select digest from family_private.commercial_sessions where uid=parent_id and kind='parent');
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
  perform family_private.qa_purge_release_only();
  insert into family_private.qa_release_only(digest,expires_at)
    select digest,least(expires_at,v_now+interval '24 hours')
    from family_private.commercial_sessions
    where uid=any(candidates) and kind='device' and revoked_at is null and expires_at>v_now
    on conflict(digest) do nothing;
  delete from family_private.commercial_sessions where uid=any(candidates) and kind='device';
  delete from family_private.devices where uid=any(candidates);
  delete from family_private.account_roles where uid=any(candidates) and kind='device';
  return true;
end $$;
revoke all on function family_private.qa_issue_deletion_challenge(bytea,bytea), family_private.qa_purge_release_only(),
 family_private.qa_release_only_valid(bytea),
 family_private.qa_delete_parent(bytea,text,bytea) from public,anon,authenticated;
grant execute on function family_private.qa_issue_deletion_challenge(bytea,bytea), family_private.qa_purge_release_only(),
 family_private.qa_release_only_valid(bytea),
 family_private.qa_delete_parent(bytea,text,bytea) to family_backend;
commit;
