// Assemble an audited additive upgrade for the ONE authorized, empty closed
// OAuth test database. This script has no credentials, network, or DB access.
// It does NOT execute SQL. Do not run its output without dedicated approval.
import {readFile,writeFile} from 'node:fs/promises';
import {createHash} from 'node:crypto';
import {fileURLToPath} from 'node:url';
import {resolve,dirname} from 'node:path';
const root=resolve(dirname(fileURLToPath(import.meta.url)),'..','backend','family');
if(process.argv.length!==3)throw Error('Usage: node scripts/package-closed-test-upgrade.mjs NEW_SQL_FILE');
const guard=`begin;
set local lock_timeout='5s';
set local statement_timeout='30s';
do $guard$
begin
  if current_database()<>'wifilimit_auth_test' or current_user<>'wifilimit_auth_test_owner' then
    raise exception 'Expected the dedicated closed-test database and its owner';
  end if;
  if not exists(select 1 from pg_roles where rolname='family_backend' and not rolsuper and not rolbypassrls and not rolcanlogin and not rolcreaterole and not rolcreatedb)
    or not exists(select 1 from pg_roles where rolname='family_auth_test_api' and rolcanlogin and not rolsuper and not rolbypassrls)
    or not pg_has_role('family_auth_test_api','family_backend','MEMBER') then
    raise exception 'Unexpected dedicated runtime roles';
  end if;
  if to_regclass('family_private.commercial_sessions') is null or
    to_regclass('family_private.google_parent_accounts') is null or
    to_regclass('family_private.commercial_test_budget') is null or
    to_regclass('family_private.daily_grants') is null or
    to_regprocedure('family_private.grant_today(uuid,uuid,bigint,uuid,date,integer)') is null or
    to_regprocedure('family_private.clock_report(uuid,uuid,bigint,bigint,integer,text,text,date,integer)') is null then
    raise exception 'Baseline incomplete: no automatic repair';
  end if;
  if to_regclass('family_private.session_rotation_receipts') is not null or
     to_regclass('family_private.release_only') is not null or
     to_regclass('family_private.deletion_challenges') is not null or
     to_regclass('family_private.deletion_receipts') is not null or
     to_regprocedure('family_private.renew_session_safe(bytea,bytea)') is not null or
     to_regprocedure('family_private.delete_commercial_parent(bytea,text,bytea,bytea)') is not null then
    raise exception 'This upgrade is not a reinitialization; inspect existing migration state';
  end if;
end $guard$;
-- Freeze writes to the private graph for the empty-database check and upgrade.
lock table family_private.account_roles, family_private.parents,
  family_private.child_profiles, family_private.devices, family_private.invites,
  public.family_links, public.family_policies, public.family_device_status,
  family_private.daily_grants, family_private.google_parent_accounts,
  family_private.google_challenges, family_private.commercial_sessions
  in share row exclusive mode;
do $guard$
begin
  if exists(select 1 from family_private.account_roles) or exists(select 1 from family_private.parents)
    or exists(select 1 from family_private.child_profiles) or exists(select 1 from family_private.devices)
    or exists(select 1 from family_private.invites) or exists(select 1 from public.family_links)
    or exists(select 1 from public.family_policies) or exists(select 1 from public.family_device_status)
    or exists(select 1 from family_private.daily_grants) or exists(select 1 from family_private.google_parent_accounts)
    or exists(select 1 from family_private.commercial_sessions) then
    raise exception 'Closed-test database is no longer empty; abort for separate review';
  end if;
end $guard$;
`;
const names=['schema.session-renewal.sql','schema.account-deletion.sql'];
const bodies=[];
for(const name of names){
  const source=await readFile(resolve(root,name),'utf8');
  if(!/^begin;\s*$/im.test(source)||!/commit;\s*$/i.test(source))throw Error('Expected transactional migration: '+name);
  bodies.push(source.replace(/^begin;\s*$/im,'').replace(/commit;\s*$/i,''));
}
const verify=`
do $guard$
begin
  if to_regclass('family_private.session_rotation_receipts') is null or
    to_regclass('family_private.release_only') is null or
    to_regprocedure('family_private.renew_session_safe(bytea,bytea)') is null or
    to_regprocedure('family_private.delete_commercial_parent(bytea,text,bytea,bytea)') is null or
    to_regprocedure('family_private.resolve_account_deletion(bytea,bytea)') is null or
    to_regprocedure('family_private.prune_deletion_artifacts()') is null then
    raise exception 'Upgrade verification failed';
  end if;
  if has_table_privilege('anon','family_private.release_only','SELECT') or
     has_table_privilege('authenticated','family_private.deletion_receipts','SELECT') or
     has_table_privilege('authenticated','family_private.session_rotation_receipts','SELECT') then
    raise exception 'Unexpected public access';
  end if;
end $guard$;
commit;
`;
const sql=guard+bodies.join('\n')+verify;
await writeFile(resolve(process.argv[2]),sql,{flag:'wx',mode:0o600});
console.log('Closed-test SQL upgrade assembled. SHA-256: '+createHash('sha256').update(sql).digest('hex'));
