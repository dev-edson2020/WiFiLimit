-- QA ONLY: optional trial for registered family-mode adult accounts.
-- No paywall, purchase, production route or deployment. Router-only eligibility
-- requires its own verified setup design and is deliberately not implemented.
begin;
create table family_private.qa_pro_trials (
  parent_uid uuid primary key references family_private.parents(uid) on delete cascade,
  started_at timestamptz not null,
  expires_at timestamptz not null,
  check(expires_at = started_at + interval '168 hours')
);
alter table family_private.qa_pro_trials enable row level security;
revoke all on family_private.qa_pro_trials from public,anon,authenticated;
grant select,insert,delete on family_private.qa_pro_trials to family_backend;
create policy qa_trial_backend on family_private.qa_pro_trials to family_backend using(true) with check(true);

create function family_private.qa_trial(p_session bytea,p_accept boolean)
returns jsonb language plpgsql security invoker set search_path='' as $$
declare adult uuid; v_now timestamptz; trial family_private.qa_pro_trials%rowtype;
begin
  if p_session is null or octet_length(p_session)<>32 or p_accept is null then return null; end if;
  -- Serialize issuance with account deletion. Same lock ordering as deletion.
  lock table family_private.parents in share row exclusive mode;
  select s.uid into adult from family_private.commercial_sessions s
    join family_private.parents p on p.uid=s.uid
    where s.digest=p_session and s.kind='parent' and s.revoked_at is null
      and s.expires_at>clock_timestamp();
  if adult is null then return null; end if;
  v_now:=clock_timestamp();
  select * into trial from family_private.qa_pro_trials where parent_uid=adult;
  -- Do not restart/extend an existing trial, including an expired one.
  if not found and p_accept and exists(
    select 1 from public.family_links l
    join public.family_policies p on p.link_id=l.id
    join public.family_device_status s on s.link_id=l.id
    where l.parent_uid=adult and l.active and s.applied_revision=p.revision
      and s.status in ('counting','blocked','paused')
      and s.reported_at>v_now-interval '90 seconds' and s.reported_at<=v_now
  ) then
    insert into family_private.qa_pro_trials(parent_uid,started_at,expires_at)
      values(adult,v_now,v_now+interval '168 hours')
      on conflict do nothing;
    select * into trial from family_private.qa_pro_trials where parent_uid=adult;
  end if;
  if trial.parent_uid is null then
    return jsonb_build_object('tier','FREE','serverTime',v_now,'trialUsed',false);
  end if;
  return jsonb_build_object('tier',case when v_now>=trial.started_at and v_now<trial.expires_at then 'TRIAL' else 'FREE' end,
    'serverTime',v_now,'trialUsed',true,'startedAt',trial.started_at,'expiresAt',trial.expires_at);
end $$;
revoke all on function family_private.qa_trial(bytea,boolean) from public,anon,authenticated;
grant execute on function family_private.qa_trial(bytea,boolean) to family_backend;
commit;
