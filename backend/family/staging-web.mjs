import pg from 'pg';
import { createFamilyCommands, createFamilyHandler } from './family-api.mjs';
import { createScopedQuery } from './transport.mjs';
import { parseStagingConfig } from './staging-server.mjs';
import { stagingHealth } from './staging-db.mjs';

const paths=new Set(['/health','/v1/links','/v1/children','/v1/register','/v1/children/create','/v1/children/rename','/v1/children/assign','/v1/pairing/invite','/v1/pairing/claim','/v1/pairing/claim-code','/v1/pairing/approve','/v1/pairing/revoke','/v1/links/revoke','/v1/policy','/v1/report','/v1/bonus','/v1/report-clock']);
const json=(status,value)=>new Response(JSON.stringify(value),{status,headers:{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'}});

/** Request-scoped HTTP entrypoint, without a persistent HTTP listener.
 * Lazy initialization allows a disabled staging deployment to fail closed. */
export function createStagingWebHandler({getRuntime,clock=Date.now,onError=()=>{}}) {
  return async request=>{
    if(request.headers.has('Origin'))return json(403,{error:'origin_not_allowed'});
    if(!['GET','POST'].includes(request.method))return json(405,{error:'method_not_allowed'});
    const url=new URL(request.url);
    let path=url.pathname;
    // A Vercel rewrite may expose the original route or its internal target.
    if(path==='/api/index'||path==='/api/index.mjs') {
      const routes=url.searchParams.getAll('wifilimit_route');
      if(routes.length!==1)return json(404,{error:'not_found'});
      path=routes[0];
    }
    if(!paths.has(path))return json(404,{error:'not_found'});
    if(path==='/health'&&request.method!=='GET')return json(405,{error:'method_not_allowed'});
    try {
      const runtime=getRuntime();
      if(clock()>=runtime.endsAt)return json(503,{ok:false});
      if(path==='/health'){
        const ok=await runtime.health()===true;
        return json(ok?200:503,{ok});
      }
      if(url.pathname!==path){
        const target=new URL(path,url.origin);
        request=new Request(target,request);
      }
      return await runtime.handle(request);
    } catch(error) {
      onError(error);
      return json(503,{ok:false});
    }
  };
}

export function makeVercelRuntime(env,{diagnostic=()=>{}}={}) {
  // Marketplace owner variables must never be connected to the deployed runtime.
  if(Object.keys(env).some(k=>/^(DATABASE_URL|POSTGRES_|PGHOST|PGUSER|PGPASSWORD|PGDATABASE|NEON_|AWS_ACCESS_KEY_ID|AWS_SECRET_ACCESS_KEY)/.test(k)))
    throw new Error('Unscoped marketplace credentials are not permitted in staging');
  const config=parseStagingConfig(env);
  const pool=new pg.Pool({connectionString:config.connectionString,ssl:{rejectUnauthorized:true},enableChannelBinding:true,max:2,
    connectionTimeoutMillis:7000,idleTimeoutMillis:5000,statement_timeout:10000,application_name:'wifilimit-vercel-staging'});
  pool.on('error',()=>console.error('Staging database connection interrupted'));
  const scoped=createScopedQuery(pool);
  return {endsAt:config.endsAt,health:()=>stagingHealth(pool,scoped,{diagnostic}),handle:createFamilyHandler({
    authenticate:config.authenticate,commands:createFamilyCommands(scoped)
  })};
}
