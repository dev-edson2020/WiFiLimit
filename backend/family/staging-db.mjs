import { readFile } from 'node:fs/promises';

const NAME='wifilimit_staging';
const PASSWORD=/^[A-Za-z0-9_-]{43}$/;
const ROLES=['anon','authenticated','service_role','family_backend','family_api'];

/** Only a new empty dedicated database; refuse existing app data/roles.
 * The calling admin stays outside the running web service. */
export async function bootstrapStagingDatabase(client, runtimePassword) {
  if(!PASSWORD.test(runtimePassword))throw new Error('Use a random 256-bit runtime password');
  await client.query('BEGIN');
  try{
    const name=(await client.query('select current_database() as name')).rows[0].name;
    if(name!==NAME)throw new Error('Not the dedicated staging database');
    // A dedicated project/cluster is required, and pre-existing role/schema
    // state is an error, not permission to overwrite another application.
    const schemas=(await client.query("select nspname from pg_namespace where nspname in ('auth','family_private')")).rowCount;
    const tables=(await client.query("select 1 from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname='public' and c.relkind in ('r','p','v','m','f','S') limit 1")).rowCount;
    const roles=(await client.query('select 1 from pg_roles where rolname=any($1::text[])',[ROLES])).rowCount;
    if(schemas||tables||roles)throw new Error('Staging database or roles not empty');
    await client.query(`
      create role anon nologin nosuperuser nocreatedb nocreaterole nobypassrls;
      create role authenticated nologin nosuperuser nocreatedb nocreaterole nobypassrls;
      create role service_role nologin nosuperuser nocreatedb nocreaterole nobypassrls;
      create role family_backend nologin nosuperuser nocreatedb nocreaterole nobypassrls;
      create role family_api login noinherit nosuperuser nocreatedb nocreaterole nobypassrls password '${runtimePassword}';
      grant family_backend to family_api;
      revoke create on schema public from public;
      create schema auth;
      create function auth.uid() returns uuid language sql stable set search_path='' as
        $$select nullif(pg_catalog.current_setting('request.jwt.claim.sub',true),'')::uuid$$;
      revoke all on schema auth from public;
      revoke all on function auth.uid() from public;
      grant usage on schema auth to anon,authenticated,service_role,family_backend;
      grant execute on function auth.uid() to anon,authenticated,service_role,family_backend;
    `);
    const schema=await readFile(new URL('./schema.prototype.sql',import.meta.url),'utf8');
    if(!/\bbegin;\s*/i.test(schema)||!/commit;\s*$/i.test(schema))throw new Error('Expected one transactional schema');
    await client.query(schema.replace(/\bbegin;\s*/i,'').replace(/commit;\s*$/i,''));
    await client.query('COMMIT');
  }catch(error){
    await client.query('ROLLBACK').catch(()=>{});
    throw error;
  }
}

export function validateStagingDbUrl(raw,{runtime=false}={}) {
  let url;try{url=new URL(raw)}catch{throw new Error('Invalid staging database URL')}
  if(!['postgres:','postgresql:'].includes(url.protocol)||url.pathname!='/'+NAME||
     !url.password||!url.username||url.hash||
     !/\.(render\.com|neon\.tech)$/i.test(url.hostname))throw new Error('Dedicated staging database required');
  // Only strip a provider's sslmode parameter after accepting its documented
  // secure value: node-postgres otherwise overrides explicit TLS options.
  for(const [key,value] of url.searchParams){
    if(key==='sslmode'&&['require','verify-full'].includes(value))continue;
    if(key==='channel_binding'&&value==='require'&&/\.neon\.tech$/i.test(url.hostname))continue;
    throw new Error('Unexpected database URL parameter');
  }
  url.search=''; 
  if(runtime&&decodeURIComponent(url.username)!=='family_api')throw new Error('Dedicated runtime DB login required');
  if(!runtime&&decodeURIComponent(url.username)==='family_api')throw new Error('Provisioning requires separate administrator');
  return url;
}

export async function stagingHealth(pool,query,{diagnostic=()=>{}}={}) {
  try {
    const login=(await pool.query("select current_user as name, current_database() as db")).rows[0];
    if(login.name!=='family_api'||login.db!==NAME){diagnostic('incorrect_database_login');return false;}
    const role=(await query("select current_user as name,rolsuper,rolbypassrls,rolcreaterole,rolcreatedb,rolcanlogin from pg_roles where rolname=current_user")).rows[0];
    if(!role||role.name!=='family_backend'||role.rolsuper||role.rolbypassrls||role.rolcreaterole||role.rolcreatedb||role.rolcanlogin){diagnostic('incorrect_database_role');return false;}
    const tables=await query("select to_regclass('family_private.account_roles') is not null and to_regclass('public.family_links') is not null as ready");
    const ready=tables.rows[0]?.ready===true; if(!ready)diagnostic('missing_database_schema');return ready;
  }catch(error){const code=typeof error.code==='string'&&/^[A-Z0-9_]{3,45}$/.test(error.code)?error.code:'unknown';diagnostic('database_check_failed_'+code);return false;}
}
