import {readFile} from 'node:fs/promises';
export const DB='wifilimit_auth_test';
export const LOGIN='family_auth_test_api';
const roles=['anon','authenticated','service_role','family_backend',LOGIN];
export function validateCommercialTestDbUrl(raw,{runtime=false}={}) {
  let url;try{url=new URL(raw)}catch{throw new Error('Invalid dedicated test database URL')}
  if(!['postgres:','postgresql:'].includes(url.protocol)||url.pathname!='/'+DB||!url.password||!url.username||url.hash||
    !/\.neon\.tech$/i.test(url.hostname)||url.port&&url.port!=='5432')throw new Error('Only a dedicated Neon test database is permitted');
  for(const [key,value] of url.searchParams){
    if(key==='sslmode'&&['require','verify-full'].includes(value))continue;
    if(key==='channel_binding'&&value==='require')continue;
    throw new Error('Unexpected database URL parameter');
  }
  if((decodeURIComponent(url.username)===LOGIN)!==runtime)throw new Error('Separate provisioning and runtime roles required');
  url.search=''; return url;
}
export async function bootstrapCommercialTestDatabase(client,password) {
  if(typeof password!=='string'||!/^[A-Za-z0-9_-]{43}$/.test(password))throw new Error('Use a random 256-bit runtime password');
  await client.query('BEGIN');
  try{
    const name=(await client.query('select current_database() as name')).rows[0].name;
    if(name!==DB)throw new Error('Dedicated empty OAuth test database required');
    const schemas=(await client.query("select nspname from pg_namespace where nspname in ('auth','family_private')")).rowCount;
    const objects=(await client.query("select 1 from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname='public' and c.relkind in ('r','p','v','m','f','S') limit 1")).rowCount;
    const existing=(await client.query('select 1 from pg_roles where rolname=any($1::text[])',[roles])).rowCount;
    if(schemas||objects||existing)throw new Error('Database or cluster roles not empty; do not initialize');
    await client.query(`
      create role anon nologin nosuperuser nocreatedb nocreaterole nobypassrls;
      create role authenticated nologin nosuperuser nocreatedb nocreaterole nobypassrls;
      create role service_role nologin nosuperuser nocreatedb nocreaterole nobypassrls;
      create role family_backend nologin nosuperuser nocreatedb nocreaterole nobypassrls;
      create role ${LOGIN} login noinherit nosuperuser nocreatedb nocreaterole nobypassrls password '${password}';
      grant family_backend to ${LOGIN};
      revoke create on schema public from public;
      create schema auth;
      create function auth.uid() returns uuid language sql stable set search_path='' as
        $$select nullif(pg_catalog.current_setting('request.jwt.claim.sub',true),'')::uuid$$;
      revoke all on schema auth from public;
      revoke all on function auth.uid() from public;
      grant usage on schema auth to anon,authenticated,service_role,family_backend;
      grant execute on function auth.uid() to anon,authenticated,service_role,family_backend;
    `);
    for(const file of ['schema.prototype.sql','schema.commercial-auth.sql','schema.bonus.sql','schema.commercial-test-limit.sql','schema.session-renewal.sql','schema.account-deletion.sql']) {
      const migration=await readFile(new URL('./'+file,import.meta.url),'utf8');
      if(!/\bbegin;\s*/i.test(migration)||!/commit;\s*$/i.test(migration))throw new Error('Expected transactional migration');
      await client.query(migration.replace(/\bbegin;\s*/i,'').replace(/commit;\s*$/i,''));
    }
    await client.query('COMMIT');
  }catch(error){await client.query('ROLLBACK').catch(()=>{});throw error;}
}
export function createCommercialTestBudget(query) {
  if(typeof query!=='function')throw new TypeError('Scoped query required');
  return async bucket=>{
    if(!['auth','family'].includes(bucket))return false;
    return (await query('select family_private.consume_commercial_test_budget($1) as allowed',[bucket])).rows[0]?.allowed===true;
  };
}
export async function verifyCommercialTestDatabase(pool,query) {
  const login=(await pool.query('select current_user as name,current_database() as db')).rows[0];
  if(login?.name!==LOGIN||login?.db!==DB)return false;
  const role=(await query('select current_user as name,rolsuper,rolbypassrls,rolcreaterole,rolcreatedb,rolcanlogin from pg_roles where rolname=current_user')).rows[0];
  if(!role||role.name!=='family_backend'||role.rolsuper||role.rolbypassrls||role.rolcreaterole||role.rolcreatedb||role.rolcanlogin)return false;
  return (await query("select to_regclass('family_private.commercial_sessions') is not null and to_regclass('family_private.commercial_test_budget') is not null and to_regclass('public.family_links') is not null and to_regclass('family_private.daily_grants') is not null and to_regprocedure('family_private.grant_today(uuid,uuid,bigint,uuid,date,integer)') is not null and to_regprocedure('family_private.clock_report(uuid,uuid,bigint,bigint,integer,text,text,date,integer)') is not null and to_regclass('family_private.session_rotation_receipts') is not null and to_regprocedure('family_private.renew_session_safe(bytea,bytea)') is not null and to_regprocedure('family_private.delete_commercial_parent(bytea,text,bytea,bytea)') is not null and to_regclass('family_private.release_only') is not null and to_regprocedure('family_private.resolve_account_deletion(bytea,bytea)') is not null and to_regprocedure('family_private.prune_deletion_artifacts()') is not null as ready")).rows[0]?.ready===true;
}
