-- Isolated migration after schema.prototype.sql. No hosted provisioning.
begin;
alter table public.family_device_status add column bonus_zone text, add column bonus_day date,
 add column clock_sequence bigint;
alter table public.family_policies add column bonus_minutes integer not null default 0 check (bonus_minutes between 0 and 1440),
 add column bonus_date date, add column bonus_until timestamptz, add column grant_zone text;
create table family_private.daily_grants (
 link_id uuid not null references public.family_links(id) on delete cascade,
 request_id uuid not null, grant_day date not null, minutes int not null check(minutes in (15,30,60)),
 revision bigint not null, primary key(link_id,request_id), unique(link_id,revision)
);
alter table family_private.daily_grants enable row level security;
revoke all on family_private.daily_grants from public,anon,authenticated;
grant select,insert on family_private.daily_grants to family_backend;
create policy backend_grants on family_private.daily_grants to family_backend using(true) with check(true);

create function family_private.clock_report(l uuid,u uuid,r bigint,seq bigint,used integer,st text,z text,d date,extra integer)
returns boolean language plpgsql security invoker set search_path='' as $$
declare p public.family_policies; t timestamptz;
begin
 perform 1 from public.family_links where id=l and active and device_uid=u for update;
 if not found then return false; end if;
 select * into p from public.family_policies where link_id=l;
 t:=clock_timestamp();
 if not found or p.revision<>r or not exists(select 1 from pg_timezone_names where name=z)
    or d is distinct from (t at time zone z)::date then return false; end if;
 if p.bonus_until>t then
   if p.grant_zone<>z or p.bonus_date<>d or extra<>p.bonus_minutes then return false; end if;
 elsif extra<>0 then return false; end if;
 if not family_private.report_status(l,u,r,seq,used,st) then return false; end if;
 update public.family_device_status set bonus_zone=z,bonus_day=d,clock_sequence=seq where link_id=l;
 return true;
end $$;

create function family_private.grant_today(l uuid,u uuid,r bigint,k uuid,d date,m integer)
returns bigint language plpgsql security invoker set search_path='' as $$
declare p public.family_policies; s public.family_device_status; prior family_private.daily_grants;
 t timestamptz; expiry timestamptz; total integer;
begin
 perform 1 from public.family_links where id=l and active and parent_uid=u for update;
 if not found or m not in (15,30,60) or r<1 or r>=9223372036854775807 then return null; end if;
 select * into s from public.family_device_status where link_id=l;
 t:=clock_timestamp();
 if not found or s.clock_sequence is distinct from s.report_seq or s.bonus_zone is null or
    s.bonus_day is distinct from d or d is distinct from (t at time zone s.bonus_zone)::date then return null; end if;
 select * into prior from family_private.daily_grants where link_id=l and request_id=k;
 if found then
   if prior.grant_day=d and prior.minutes=m and prior.revision=r+1 then return prior.revision; end if;
   return null;
 end if;
 select * into p from public.family_policies where link_id=l;
 if not found or p.revision<>r or s.applied_revision<>r or s.status not in ('counting','blocked','paused')
    or s.reported_at not between t-interval '90 seconds' and t then return null; end if;
 expiry:=((d+1)::timestamp at time zone s.bonus_zone);
 if expiry<=t or (p.bonus_date is not null and (p.bonus_date>d or
    (p.bonus_date=d and (p.grant_zone<>s.bonus_zone or p.bonus_until<>expiry)) or
    (p.bonus_date<>d and p.bonus_until>t))) then return null; end if;
 total:=m+case when p.bonus_date=d then p.bonus_minutes else 0 end;
 if total+p.limit_minutes>1440 then return null; end if;
 insert into family_private.daily_grants values(l,k,d,m,r+1);
 update public.family_policies set bonus_minutes=total,bonus_date=d,bonus_until=expiry,
   grant_zone=s.bonus_zone,revision=r+1,updated_at=t where link_id=l;
 return r+1;
end $$;
revoke all on function family_private.clock_report(uuid,uuid,bigint,bigint,integer,text,text,date,integer),
 family_private.grant_today(uuid,uuid,bigint,uuid,date,integer) from public,anon,authenticated;
grant execute on function family_private.clock_report(uuid,uuid,bigint,bigint,integer,text,text,date,integer),
 family_private.grant_today(uuid,uuid,bigint,uuid,date,integer) to family_backend;
commit;
