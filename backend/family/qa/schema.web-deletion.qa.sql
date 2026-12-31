-- Isolated proof for the Google Play out-of-app deletion requirement.
-- NOT in hosted startup, packaging, migrations, or routing.
begin;
create table family_private.qa_web_erase_challenges (
  nonce_digest bytea primary key check(octet_length(nonce_digest)=32),
  proof_digest bytea not null unique check(octet_length(proof_digest)=32),
  expires_at timestamptz not null,
  check(nonce_digest<>proof_digest)
);
alter table family_private.qa_web_erase_challenges enable row level security;
revoke all on family_private.qa_web_erase_challenges from public,anon,authenticated;
grant select,insert,delete on family_private.qa_web_erase_challenges to family_backend;
create policy qa_web_erase_backend on family_private.qa_web_erase_challenges
  for all to family_backend using(true) with check(true);

create function family_private.qa_issue_web_erase(p_nonce bytea,p_proof bytea)
returns boolean language plpgsql security invoker set search_path='' as $$
begin
  if p_nonce is null or p_proof is null or octet_length(p_nonce)<>32 or octet_length(p_proof)<>32 or p_nonce=p_proof then
    return false;
  end if;
  lock table family_private.qa_web_erase_challenges in share row exclusive mode;
  delete from family_private.qa_web_erase_challenges where expires_at<=clock_timestamp();
  if (select count(*) from family_private.qa_web_erase_challenges)>=10000 then return false; end if;
  insert into family_private.qa_web_erase_challenges(nonce_digest,proof_digest,expires_at)
    values(p_nonce,p_proof,clock_timestamp()+interval '5 minutes') on conflict do nothing;
  return found;
end $$;

-- Called only after Google signature, audience, issuer and purpose-specific
-- nonce verification AND explicit user confirmation.
-- No family login is created for a user without an account. The temporary
-- session only exists inside this transaction and is deleted before commit.
create function family_private.qa_web_erase(p_sub text,p_nonce bytea,p_proof bytea,p_assertion bytea)
returns text language plpgsql security invoker set search_path='' as $$
declare adult uuid; v_now timestamptz;
begin
  if p_sub is null or char_length(p_sub) not between 1 and 255 or p_nonce is null or p_proof is null or p_assertion is null
    or octet_length(p_nonce)<>32 or octet_length(p_proof)<>32 or octet_length(p_assertion)<>32
    or p_nonce=p_proof then return 'unauthorized'; end if;
  -- Match the in-app deletion order; web challenge table last.
  lock table family_private.account_roles, family_private.parents,
    family_private.child_profiles, family_private.devices, family_private.invites,
    public.family_links, family_private.google_parent_accounts,
    family_private.google_challenges, family_private.commercial_sessions, family_private.session_rotation_receipts,
    family_private.deletion_challenges, family_private.release_only, family_private.deletion_receipts,
    family_private.qa_web_erase_challenges in share row exclusive mode;
  v_now:=clock_timestamp();
  if exists(select 1 from family_private.deletion_receipts
    where session_digest=p_proof and nonce_digest=p_nonce and assertion_digest=p_assertion and expires_at>v_now)
    then return 'deleted'; end if;
  delete from family_private.qa_web_erase_challenges
    where nonce_digest=p_nonce and proof_digest=p_proof and expires_at>v_now;
  if not found then return 'unauthorized'; end if;
  select parent_uid into adult from family_private.google_parent_accounts where google_sub=p_sub;
  if not found then return 'absent'; end if;
  -- The proof digest is not stored as a session until now. No bearer credential
  -- ever becomes visible to a concurrent transaction: delete succeeds or the
  -- entire transaction rolls back.
  insert into family_private.commercial_sessions(digest,uid,kind,expires_at)
    values(p_proof,adult,'parent',v_now+interval '5 minutes');
  insert into family_private.deletion_challenges(digest,session_digest,expires_at)
    values(p_nonce,p_proof,v_now+interval '5 minutes');
  if not family_private.delete_commercial_parent(p_proof,p_sub,p_nonce,p_assertion)
    then raise exception 'web deletion not committed'; end if;
  return 'deleted';
end $$;

create function family_private.qa_web_erase_status(p_nonce bytea,p_proof bytea)
returns text language sql security invoker set search_path='' as $$
  select case when exists(select 1 from family_private.deletion_receipts
    where session_digest=p_proof and nonce_digest=p_nonce and expires_at>clock_timestamp())
    then 'deleted' else 'unknown' end
$$;
revoke all on function family_private.qa_issue_web_erase(bytea,bytea), family_private.qa_web_erase(text,bytea,bytea,bytea),
  family_private.qa_web_erase_status(bytea,bytea) from public,anon,authenticated;
grant execute on function family_private.qa_issue_web_erase(bytea,bytea), family_private.qa_web_erase(text,bytea,bytea,bytea),
  family_private.qa_web_erase_status(bytea,bytea) to family_backend;
commit;
