-- Local-testable PostgreSQL prototype. NOT a deployed Supabase migration.
-- On Supabase auth.uid(), authenticated, anon and service_role are provided
-- by the platform; family_backend is an administrator-created NOLOGIN role
-- with no BYPASSRLS, granted to one dedicated backend login. Identity must be derived by the authenticated server,
-- never from IDs supplied in the HTTP body.
begin;

create schema family_private;
revoke all on schema family_private from public, anon, authenticated;
grant usage on schema family_private to service_role, family_backend;

create table family_private.account_roles (
  uid uuid primary key,
  kind text not null check (kind in ('parent','device')),
  notice_version text not null check (notice_version = 'family-alpha-v1'),
  consented_at timestamptz not null default clock_timestamp(),
  unique(uid,kind)
);

create table family_private.parents (
  uid uuid primary key,
  kind text not null default 'parent' check (kind='parent'),
  registered_at timestamptz not null default clock_timestamp(),
  issue_window timestamptz,
  issue_count integer not null default 0 check (issue_count between 0 and 5),
  foreign key(uid,kind) references family_private.account_roles(uid,kind)
);
-- Profiles belong to the verified responsible adult. Names never reach a
-- child device directly; this table is private, with no authenticated grant.
create table family_private.child_profiles (
  id uuid primary key default gen_random_uuid(),
  parent_uid uuid not null references family_private.parents(uid),
  display_name text not null check (char_length(display_name) between 1 and 48
    and display_name = btrim(display_name) and display_name !~ '[[:cntrl:]]'),
  created_at timestamptz not null default clock_timestamp(),
  unique(id,parent_uid)
);
create index child_profiles_parent_created on family_private.child_profiles(parent_uid,created_at);

create table family_private.devices (
  uid uuid primary key,
  kind text not null default 'device' check (kind='device'),
  consented_at timestamptz not null default clock_timestamp(),
  claim_window timestamptz,
  claim_count integer not null default 0 check (claim_count between 0 and 10),
  foreign key(uid,kind) references family_private.account_roles(uid,kind)
);
create table family_private.invites (
  id uuid primary key default gen_random_uuid(),
  parent_uid uuid not null references family_private.parents(uid),
  digest bytea not null unique check (octet_length(digest) = 32),
  issued_at timestamptz not null default clock_timestamp(),
  expires_at timestamptz not null,
  state text not null default 'open' check (state in ('open','claimed','approved','revoked')),
  device_uid uuid references family_private.devices(uid),
  check (expires_at > issued_at and expires_at <= issued_at + interval '5 minutes'),
  check (device_uid is null or device_uid <> parent_uid),
  check ((state = 'open' and device_uid is null)
    or (state in ('claimed','approved') and device_uid is not null) or state = 'revoked')
);
create index invites_parent_expiry on family_private.invites(parent_uid, expires_at);

create table public.family_links (
  id uuid primary key default gen_random_uuid(),
  parent_uid uuid not null references family_private.parents(uid),
  device_uid uuid not null references family_private.devices(uid),
  child_id uuid,
  foreign key(child_id,parent_uid) references family_private.child_profiles(id,parent_uid),
  active boolean not null default true,
  created_at timestamptz not null default clock_timestamp(),
  revoked_at timestamptz,
  check (parent_uid <> device_uid),
  check ((active and revoked_at is null) or (not active and revoked_at is not null))
);
create unique index family_links_one_active_device on public.family_links(device_uid) where active;
create index family_links_active_parent on public.family_links(parent_uid) where active;
create index family_links_active_child on public.family_links(parent_uid,child_id) where active;

create table public.family_policies (
  link_id uuid primary key references public.family_links(id) on delete cascade,
  revision bigint not null check (revision > 0),
  limit_minutes integer not null check (limit_minutes between 1 and 1440),
  schedule_enabled boolean not null,
  day_mask integer not null check (day_mask between 0 and 127),
  start_minute integer not null check (start_minute between 0 and 1439),
  end_minute integer not null check (end_minute between 0 and 1439),
  manual_pause boolean not null default false,
  updated_at timestamptz not null default clock_timestamp(),
  check (not schedule_enabled or (day_mask > 0 and start_minute <> end_minute))
);

-- Single latest summary; not browsing history, IP, SSID, location or app list.
create table public.family_device_status (
  link_id uuid primary key references public.family_links(id) on delete cascade,
  applied_revision bigint not null check (applied_revision >= 0),
  report_seq bigint not null check (report_seq > 0),
  used_seconds integer not null check (used_seconds between 0 and 86400),
  status text not null check (status in ('inactive','counting','blocked','paused','error')),
  reported_at timestamptz not null default clock_timestamp()
);

alter table family_private.account_roles enable row level security;
alter table family_private.parents enable row level security;
alter table family_private.child_profiles enable row level security;
alter table family_private.devices enable row level security;
alter table family_private.invites enable row level security;
alter table public.family_links enable row level security;
alter table public.family_policies enable row level security;
alter table public.family_device_status enable row level security;

-- Explicit deny-by-default, independent of Data API defaults.
revoke all on family_private.account_roles, family_private.parents, family_private.child_profiles, family_private.devices, family_private.invites from public, anon, authenticated;
revoke all on public.family_links, public.family_policies, public.family_device_status from public, anon, authenticated;
grant select,insert,update,delete on family_private.account_roles, family_private.parents, family_private.child_profiles, family_private.devices, family_private.invites to service_role, family_backend;
grant select,insert,update,delete on public.family_links, public.family_policies, public.family_device_status to service_role, family_backend;
grant select on public.family_links, public.family_policies, public.family_device_status to authenticated;

-- Dedicated server role has access ONLY to this application's tables, not
-- broad BYPASSRLS. Production login uses SET LOCAL ROLE family_backend.
create policy backend_child_rows on family_private.child_profiles for all to family_backend using (true) with check (true);
create policy backend_parent_rows on family_private.parents for all to family_backend using (true) with check (true);
create policy backend_device_rows on family_private.devices for all to family_backend using (true) with check (true);
create policy backend_role_rows on family_private.account_roles for all to family_backend using (true) with check (true);
create policy backend_invite_rows on family_private.invites for all to family_backend using (true) with check (true);
create policy backend_link_rows on public.family_links for all to family_backend using (true) with check (true);
create policy backend_policy_rows on public.family_policies for all to family_backend using (true) with check (true);
create policy backend_status_rows on public.family_device_status for all to family_backend using (true) with check (true);

create policy active_participants on public.family_links for select to authenticated
  using (active and ((select auth.uid()) = parent_uid or (select auth.uid()) = device_uid));

create policy policy_link_members on public.family_policies for select to authenticated
  using (exists (
    select 1 from public.family_links l where l.id = link_id and l.active
      and ((select auth.uid()) = l.parent_uid or (select auth.uid()) = l.device_uid)
  ));

create policy status_link_members on public.family_device_status for select to authenticated
  using (exists (
    select 1 from public.family_links l where l.id = link_id and l.active
      and ((select auth.uid()) = l.parent_uid or (select auth.uid()) = l.device_uid)
  ));

-- Server-only functions; security invoker, no callable privileged public RPC.
-- family_backend is the least-privilege runtime role, never included in the client;
-- service_role is retained for authorized administrative maintenance.
-- Identity kind is assigned from the server-verified authentication session,
-- never from the request body. Unique role prevents silent conversion or mixing.
create function family_private.register_actor(p_uid uuid,p_kind text,p_notice text,p_consent boolean)
returns boolean
language plpgsql security invoker set search_path = '' as $$
declare v_kind text;
begin
  if p_uid is null or p_kind is null or p_kind not in ('parent','device') or
     p_notice is distinct from 'family-alpha-v1' or p_consent is distinct from true then
    return false;
  end if;
  insert into family_private.account_roles(uid,kind,notice_version) values(p_uid,p_kind,p_notice)
    on conflict(uid) do nothing;
  select kind into v_kind from family_private.account_roles where uid=p_uid for update;
  if v_kind is distinct from p_kind then return false; end if;
  if p_kind='parent' then
    insert into family_private.parents(uid) values(p_uid) on conflict(uid) do nothing;
  else
    insert into family_private.devices(uid) values(p_uid) on conflict(uid) do nothing;
  end if;
  return true;
end $$;

create function family_private.create_child(p_parent uuid,p_name text)
returns uuid
language plpgsql security invoker set search_path = '' as $$
declare v_id uuid; v_count integer;
begin
  if p_name is null or char_length(p_name) not between 1 and 48 or
     p_name <> btrim(p_name) or p_name ~ '[[:cntrl:]]' then return null; end if;
  -- Serialize creation per parent so parallel requests cannot bypass the cap.
  perform uid from family_private.parents where uid=p_parent for update;
  if not found then return null; end if;
  select count(*) into v_count from family_private.child_profiles where parent_uid=p_parent;
  if v_count >= 50 then return null; end if;
  insert into family_private.child_profiles(parent_uid,display_name)
  values(p_parent,p_name) returning id into v_id;
  return v_id;
end $$;

create function family_private.rename_child(p_parent uuid,p_child uuid,p_name text)
returns boolean
language plpgsql security invoker set search_path = '' as $$
declare v_id uuid;
begin
  if p_name is null or char_length(p_name) not between 1 and 48 or
     p_name <> btrim(p_name) or p_name ~ '[[:cntrl:]]' then return false; end if;
  update family_private.child_profiles set display_name=p_name
    where id=p_child and parent_uid=p_parent returning id into v_id;
  return v_id is not null;
end $$;

create function family_private.assign_child(p_parent uuid,p_child uuid,p_link uuid)
returns boolean
language plpgsql security invoker set search_path = '' as $$
declare v_id uuid;
begin
  -- An assignment organizes an already-consented active link. It does not
  -- alter device ID, policy, status, pairing permission or quota.
  update public.family_links l set child_id=p_child
    where l.id=p_link and l.parent_uid=p_parent and l.active
      and exists(select 1 from family_private.child_profiles c
        where c.id=p_child and c.parent_uid=p_parent)
    returning l.id into v_id;
  return v_id is not null;
end $$;

create function family_private.issue_invite(p_parent uuid, p_digest bytea)
returns uuid
language plpgsql security invoker set search_path = '' as $$
declare v_id uuid; v_now timestamptz := clock_timestamp(); v_window timestamptz; v_count integer;
begin
  if p_digest is null or octet_length(p_digest) <> 32 then return null; end if;
  select issue_window,issue_count into v_window,v_count from family_private.parents where uid=p_parent for update;
  if not found then return null; end if;
  if v_window is null or v_window <= v_now - interval '5 minutes' then
    v_window := v_now; v_count := 0;
  end if;
  if v_count >= 5 then return null; end if;
  update family_private.parents set issue_window=v_window,issue_count=v_count+1 where uid=p_parent;
  insert into family_private.invites(parent_uid,digest,issued_at,expires_at)
  values(p_parent,p_digest,v_now,v_now + interval '5 minutes')
  on conflict (digest) do nothing returning id into v_id;
  return v_id;
end $$;

create function family_private.claim_invite(p_invite uuid, p_device uuid, p_digest bytea, p_consented boolean)
returns boolean
language plpgsql security invoker set search_path = '' as $$
declare v_id uuid; v_now timestamptz := clock_timestamp(); v_window timestamptz; v_count integer;
begin
  if p_consented is distinct from true or p_digest is null or octet_length(p_digest) <> 32 then return false; end if;
  select claim_window,claim_count into v_window,v_count from family_private.devices where uid=p_device for update;
  if not found then return false; end if;
  if v_window is null or v_window <= v_now - interval '5 minutes' then
    v_window := v_now; v_count := 0;
  end if;
  if v_count >= 10 then return false; end if;
  update family_private.devices set claim_window=v_window,claim_count=v_count+1 where uid=p_device;
  update family_private.invites
    set state = 'claimed', device_uid = p_device
    where id = p_invite and state = 'open' and parent_uid <> p_device
      and digest = p_digest and expires_at > clock_timestamp()
  returning id into v_id;
  return v_id is not null;
end $$;

create function family_private.approve_invite(p_invite uuid, p_parent uuid)
returns uuid
language plpgsql security invoker set search_path = '' as $$
declare v_invite family_private.invites%rowtype; v_link uuid;
begin
  select * into v_invite from family_private.invites where id = p_invite
    and parent_uid = p_parent and state = 'claimed' and expires_at > clock_timestamp()
    for update;
  if not found then return null; end if;
  begin
    insert into public.family_links(parent_uid,device_uid) values(p_parent,v_invite.device_uid)
      returning id into v_link;
    update family_private.invites set state = 'approved' where id = p_invite and state = 'claimed';
    return v_link;
  exception when unique_violation then
    return null; -- already linked; no reassignment or approval state change
  end;
end $$;

create function family_private.revoke_invite(p_invite uuid, p_actor uuid)
returns boolean
language plpgsql security invoker set search_path = '' as $$
declare v_id uuid;
begin
  update family_private.invites set state = 'revoked'
  where id = p_invite and state in ('open','claimed') and (parent_uid = p_actor or device_uid = p_actor)
  returning id into v_id;
  return v_id is not null;
end $$;

create function family_private.revoke_link(p_link uuid, p_actor uuid)
returns boolean
language plpgsql security invoker set search_path = '' as $$
declare v_id uuid;
begin
  update public.family_links set active = false, revoked_at = clock_timestamp()
  where id = p_link and active and (parent_uid = p_actor or device_uid = p_actor) returning id into v_id;
  return v_id is not null;
end $$;

create function family_private.publish_policy(
 p_link uuid, p_parent uuid, p_expected bigint, p_limit integer,
 p_schedule boolean, p_mask integer, p_start integer, p_end integer, p_pause boolean
)
returns bigint
language plpgsql security invoker set search_path = '' as $$
declare v_link uuid; v_current bigint; v_next bigint;
begin
  if p_expected is null or p_expected < 0 or p_limit is null or p_limit not between 1 and 1440
      or p_schedule is null or p_mask is null or p_mask not between 0 and 127
      or p_start is null or p_start not between 0 and 1439
      or p_end is null or p_end not between 0 and 1439 or p_pause is null
      or (p_schedule and (p_mask = 0 or p_start = p_end)) then return null; end if;

  -- Lock the active link: rule updates and revocation serialize against it.
  select id into v_link from public.family_links where id = p_link and active and parent_uid = p_parent for update;
  if not found then return null; end if;
  select revision into v_current from public.family_policies where link_id = p_link;
  v_current := coalesce(v_current, 0);
  if p_expected <> v_current or v_current = 9223372036854775807 then return null; end if;
  v_next := v_current + 1;
  insert into public.family_policies(link_id,revision,limit_minutes,schedule_enabled,day_mask,start_minute,end_minute,manual_pause)
  values(p_link,v_next,p_limit,p_schedule,p_mask,p_start,p_end,p_pause)
  on conflict (link_id) do update set revision=excluded.revision,limit_minutes=excluded.limit_minutes,
      schedule_enabled=excluded.schedule_enabled,day_mask=excluded.day_mask,start_minute=excluded.start_minute,
      end_minute=excluded.end_minute,manual_pause=excluded.manual_pause,updated_at=clock_timestamp();
  return v_next;
end $$;

create function family_private.report_status(p_link uuid, p_device uuid, p_revision bigint, p_sequence bigint, p_used integer, p_status text)
returns boolean
language plpgsql security invoker set search_path = '' as $$
declare v_link uuid; v_current bigint; v_changed uuid;
begin
  if p_revision is null or p_revision < 0 or p_sequence is null or p_sequence <= 0 or p_used is null or p_used not between 0 and 86400
      or p_status is null or p_status not in ('inactive','counting','blocked','paused','error') then return false; end if;
  select id into v_link from public.family_links where id = p_link and active and device_uid = p_device for update;
  if not found then return false; end if;
  select revision into v_current from public.family_policies where link_id=p_link;
  if p_revision > coalesce(v_current,0) then return false; end if;
  insert into public.family_device_status(link_id,applied_revision,report_seq,used_seconds,status)
  values (p_link,p_revision,p_sequence,p_used,p_status)
  on conflict (link_id) do update set applied_revision=excluded.applied_revision,
    report_seq=excluded.report_seq,used_seconds=excluded.used_seconds,status=excluded.status,reported_at=clock_timestamp()
  where family_device_status.applied_revision < excluded.applied_revision
     or (family_device_status.applied_revision = excluded.applied_revision and family_device_status.report_seq < excluded.report_seq)
  returning link_id into v_changed;
  return v_changed is not null;
end $$;

revoke all on function family_private.register_actor(uuid,text,text,boolean),
 family_private.create_child(uuid,text),
 family_private.rename_child(uuid,uuid,text),
 family_private.assign_child(uuid,uuid,uuid),
 family_private.issue_invite(uuid,bytea),
 family_private.claim_invite(uuid,uuid,bytea,boolean),
 family_private.approve_invite(uuid,uuid),
 family_private.revoke_invite(uuid,uuid),
 family_private.revoke_link(uuid,uuid),
 family_private.publish_policy(uuid,uuid,bigint,integer,boolean,integer,integer,integer,boolean),
 family_private.report_status(uuid,uuid,bigint,bigint,integer,text)
 from public,anon,authenticated;
grant execute on function family_private.register_actor(uuid,text,text,boolean),
 family_private.create_child(uuid,text),
 family_private.rename_child(uuid,uuid,text),
 family_private.assign_child(uuid,uuid,uuid),
 family_private.issue_invite(uuid,bytea),
 family_private.claim_invite(uuid,uuid,bytea,boolean),
 family_private.approve_invite(uuid,uuid),
 family_private.revoke_invite(uuid,uuid),
 family_private.revoke_link(uuid,uuid),
 family_private.publish_policy(uuid,uuid,bigint,integer,boolean,integer,integer,integer,boolean),
 family_private.report_status(uuid,uuid,bigint,bigint,integer,text)
 to service_role, family_backend;
commit;
