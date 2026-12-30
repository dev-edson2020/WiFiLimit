-- Separate, opt-in migration for a fresh commercial database.
-- Apply only after schema.prototype.sql; NEVER apply to the live laboratory.
begin;
create table family_private.google_parent_accounts (
  google_sub text primary key check (char_length(google_sub) between 1 and 255),
  parent_uid uuid not null unique references family_private.parents(uid) deferrable initially deferred,
  created_at timestamptz not null default clock_timestamp()
);
create table family_private.google_challenges (
  digest bytea primary key check (octet_length(digest)=32),
  expires_at timestamptz not null
);
create index google_challenge_expiry on family_private.google_challenges(expires_at);
create table family_private.commercial_sessions (
  digest bytea primary key check(octet_length(digest)=32),
  uid uuid not null,
  kind text not null check(kind in ('parent','device')),
  foreign key(uid,kind) references family_private.account_roles(uid,kind),
  expires_at timestamptz not null,
  created_at timestamptz not null default clock_timestamp(),
  revoked_at timestamptz
);
create index commercial_sessions_expiry on family_private.commercial_sessions(expires_at);
alter table family_private.google_parent_accounts enable row level security;
alter table family_private.google_challenges enable row level security;
alter table family_private.commercial_sessions enable row level security;
revoke all on family_private.google_parent_accounts,family_private.google_challenges,family_private.commercial_sessions from public,anon,authenticated;
grant select,insert,update,delete on family_private.google_parent_accounts,family_private.google_challenges,family_private.commercial_sessions to family_backend;
create policy commercial_google_backend on family_private.google_parent_accounts for all to family_backend using(true) with check(true);
create policy commercial_challenge_backend on family_private.google_challenges for all to family_backend using(true) with check(true);
create policy commercial_session_backend on family_private.commercial_sessions for all to family_backend using(true) with check(true);

create function family_private.issue_google_challenge(p_digest bytea)
returns boolean language plpgsql security invoker set search_path='' as $$
declare v_digest bytea;
begin
  if p_digest is null or octet_length(p_digest)<>32 then return false; end if;
  delete from family_private.google_challenges where expires_at<=clock_timestamp();
  if (select count(*) from family_private.google_challenges)>=10000 then return false; end if;
  insert into family_private.google_challenges(digest,expires_at)
    values(p_digest,clock_timestamp()+interval '5 minutes') on conflict do nothing returning digest into v_digest;
  return v_digest is not null;
end $$;

-- Called exclusively AFTER a Google ID token's signature, issuer, audience,
-- expiration and nonce were verified server-side. The nonce is one-use and
-- consumes in the same transaction as account/session creation.
create function family_private.finish_google_login(p_sub text,p_uid uuid,p_nonce bytea,p_session bytea)
returns uuid language plpgsql security invoker set search_path='' as $$
declare v_uid uuid; v_digest bytea;
begin
  if p_sub is null or char_length(p_sub) not between 1 and 255 or
     p_uid is null or p_nonce is null or octet_length(p_nonce)<>32 or
     p_session is null or octet_length(p_session)<>32 then return null; end if;
  delete from family_private.google_challenges
    where digest=p_nonce and expires_at>clock_timestamp() returning digest into v_digest;
  if v_digest is null then return null; end if;
  insert into family_private.google_parent_accounts(google_sub,parent_uid)
    values(p_sub,p_uid) on conflict(google_sub) do nothing returning parent_uid into v_uid;
  if v_uid is not null then
    if not family_private.register_actor(v_uid,'parent','family-alpha-v1',true) then
      raise exception 'actor registration failed';
    end if;
  else
    select parent_uid into v_uid from family_private.google_parent_accounts where google_sub=p_sub;
  end if;
  if v_uid is null then raise exception 'identity mapping failed'; end if;
  insert into family_private.commercial_sessions(digest,uid,kind,expires_at)
    values(p_session,v_uid,'parent',clock_timestamp()+interval '30 days');
  return v_uid;
end $$;

-- No public child signup. A valid, open, unexpired, high-entropy QR invite
-- creates a device identity and claims that invite atomically. No link is
-- active before the separate verified parent's approval.
create function family_private.enroll_commercial_device(p_invite uuid,p_invite_digest bytea,p_uid uuid,p_session bytea)
returns uuid language plpgsql security invoker set search_path='' as $$
declare v_id uuid;
begin
  if p_invite is null or p_uid is null or p_invite_digest is null or octet_length(p_invite_digest)<>32
     or p_session is null or octet_length(p_session)<>32 then return null; end if;
  select id into v_id from family_private.invites where id=p_invite and digest=p_invite_digest
    and state='open' and expires_at>clock_timestamp() for update;
  if not found then return null; end if;
  -- Subtransaction rolls back a provisional identity if claim fails.
  begin
    if not family_private.register_actor(p_uid,'device','family-alpha-v1',true) then raise exception 'device registration failed'; end if;
    if not family_private.claim_invite(p_invite,p_uid,p_invite_digest,true) then raise exception 'claim rejected'; end if;
    insert into family_private.commercial_sessions(digest,uid,kind,expires_at)
      values(p_session,p_uid,'device',clock_timestamp()+interval '30 days');
    return p_uid;
  exception when others then
    return null;
  end;
end $$;

create function family_private.rotate_commercial_session(p_old bytea,p_new bytea)
returns table(uid uuid,kind text) language plpgsql security invoker set search_path='' as $$
begin
  if p_old is null or octet_length(p_old)<>32 or p_new is null or octet_length(p_new)<>32 or p_old=p_new then return; end if;
  return query update family_private.commercial_sessions s set digest=p_new,
    expires_at=clock_timestamp()+interval '30 days'
    where s.digest=p_old and s.revoked_at is null and s.expires_at>clock_timestamp()
    returning s.uid,s.kind;
end $$;
revoke all on function family_private.issue_google_challenge(bytea),
 family_private.finish_google_login(text,uuid,bytea,bytea),
 family_private.enroll_commercial_device(uuid,bytea,uuid,bytea),
 family_private.rotate_commercial_session(bytea,bytea) from public,anon,authenticated;
grant execute on function family_private.issue_google_challenge(bytea),
 family_private.finish_google_login(text,uuid,bytea,bytea),
 family_private.enroll_commercial_device(uuid,bytea,uuid,bytea),
 family_private.rotate_commercial_session(bytea,bytea) to family_backend;
commit;
