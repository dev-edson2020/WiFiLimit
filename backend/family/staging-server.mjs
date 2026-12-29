import pg from 'pg';
import { pathToFileURL } from 'node:url';
import { createFamilyCommands,createFamilyHandler } from './family-api.mjs';
import { createFamilyHttpServer,createScopedQuery } from './transport.mjs';
import { createStagingAuthenticator } from './staging-auth.mjs';
import { validateStagingDbUrl,stagingHealth } from './staging-db.mjs';

export function parseStagingConfig(env,clock=Date.now) {
  if(env.FAMILY_STAGING_ENABLED!=='true'||env.FAMILY_BEHIND_TLS_PROXY!=='true')
    throw new Error('Explicit closed staging behind TLS required');
  if(env.FAMILY_STAGING_ADMIN_URL||env.FAMILY_DATABASE_URL||env.FAMILY_SUPABASE_PUBLISHABLE_KEY)
    throw new Error('Do not put administrator or production credentials in staging service');
  const connectionString=validateStagingDbUrl(env.FAMILY_STAGING_DATABASE_URL,{runtime:true}).toString();
  let actors;try{actors=JSON.parse(env.FAMILY_STAGING_ACTORS_JSON??'null')}catch{throw new Error('Invalid staging identities')}
  const authenticate=createStagingAuthenticator({actors,endsAt:env.FAMILY_STAGING_END_AT,clock});
  const port=Number(env.PORT||8080);
  if(!Number.isInteger(port)||port<1||port>65535)throw new Error('Invalid port');
  return {connectionString,authenticate,port,endsAt:Date.parse(env.FAMILY_STAGING_END_AT)};
}

async function main(){
  const config=parseStagingConfig(process.env);
  const pool=new pg.Pool({connectionString:config.connectionString,ssl:{rejectUnauthorized:true},enableChannelBinding:true,max:3,
    connectionTimeoutMillis:5000,idleTimeoutMillis:10000,statement_timeout:10000,application_name:'wifilimit-staging'});
  pool.on('error',()=>console.error('Staging database connection interrupted'));
  const scoped=createScopedQuery(pool);
  if(!await stagingHealth(pool,scoped)){await pool.end();throw new Error('Staging database not provisioned safely');}
  const handler=createFamilyHandler({authenticate:config.authenticate,commands:createFamilyCommands(scoped)});
  // No browser origin, signup route or user-generated public accounts.
  const server=createFamilyHttpServer(handler,{healthCheck:()=>Date.now()<config.endsAt&&stagingHealth(pool,scoped)});
  server.on('error',()=>{console.error('Staging service could not listen');process.exitCode=1;void pool.end();});
  server.listen(config.port,'0.0.0.0',()=>console.log('WiFi Limit closed staging service listening'));
  const shutdown=()=>server.close(()=>{void pool.end();});
  process.once('SIGTERM',shutdown);process.once('SIGINT',shutdown);
}

// Importable for local tests without starting a public listener.
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href) main().catch(()=>{
  console.error('Staging service not started; check dedicated database, TLS and test identity expiry.');
  process.exitCode=1;
});
