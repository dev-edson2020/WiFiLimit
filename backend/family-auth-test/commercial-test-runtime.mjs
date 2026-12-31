import pg from 'pg';
import {createScopedQuery} from './transport.mjs';
import {createCommercialWebHandler} from './commercial-web.mjs';
import {validateCommercialTestDbUrl,createCommercialTestBudget,verifyCommercialTestDatabase} from './commercial-test-db.mjs';

const paths=new Set(['/health','/v1/auth/google/challenge','/v1/auth/google','/v1/auth/device/claim','/v1/auth/renew','/v1/auth/renew-safe','/v1/auth/session-status','/v1/auth/logout','/v1/auth/account-delete/challenge','/v1/auth/account-delete','/v1/auth/account-delete/status','/v1/links','/v1/children','/v1/register','/v1/children/create','/v1/children/rename','/v1/children/assign','/v1/pairing/invite','/v1/pairing/claim','/v1/pairing/approve','/v1/pairing/revoke','/v1/links/revoke','/v1/policy','/v1/report','/v1/bonus','/v1/report-clock']);
const json=(status,body)=>new Response(JSON.stringify(body),{status,headers:{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'}});
export function parseCommercialTestConfig(env,now=Date.now()){
  if(env.FAMILY_AUTH_TEST_ENABLED!=='true'||env.FAMILY_AUTH_TEST_BEHIND_TLS!=='true')throw new Error('Explicit closed HTTPS test required');
  const endsAt=Date.parse(env.FAMILY_AUTH_TEST_END_AT??'');
  if(!Number.isFinite(endsAt)||endsAt<=now||endsAt>now+7*86400000)throw new Error('Closed test must end within 7 days');
  // Never start a runtime carrying another service's credentials, even unused.
  if(Object.keys(env).some(k=>/^(DATABASE_URL|POSTGRES_|PGHOST|PGUSER|PGPASSWORD|PGDATABASE|NEON_|AWS_ACCESS_KEY_ID|AWS_SECRET_ACCESS_KEY|FAMILY_STAGING_|FAMILY_AUTH_TEST_ADMIN)/.test(k)))throw new Error('Unscoped credentials are not permitted');
  const db=validateCommercialTestDbUrl(env.FAMILY_AUTH_TEST_DATABASE_URL,{runtime:true});
  const webClientId=env.FAMILY_AUTH_TEST_GOOGLE_WEB_CLIENT_ID;
  if(typeof webClientId!=='string'||!/^[\w-]+\.apps\.googleusercontent\.com$/.test(webClientId))throw new Error('Exact Google Web ID required');
  const allowedTesterEmail=env.FAMILY_AUTH_TEST_EMAIL;
  if(typeof allowedTesterEmail!=='string'||!/^\S+@\S+\.\S+$/.test(allowedTesterEmail))throw new Error('Exactly one adult tester required');
  return {connectionString:db.toString(),endsAt,webClientId,allowedTesterEmail};
}
export function createCommercialTestWebHandler({getRuntime,clock=Date.now}){
  return async request=>{
    if(request.headers.has('Origin'))return json(403,{error:'origin_not_allowed'});
    if(!['GET','POST'].includes(request.method))return json(405,{error:'method_not_allowed'});
    const url=new URL(request.url);let path=url.pathname;
    if(path==='/api/index'||path==='/api/index.mjs'){
      const routes=url.searchParams.getAll('wifilimit_route');if(routes.length!==1)return json(404,{error:'not_found'});path=routes[0];
    }
    if(!paths.has(path))return json(404,{error:'not_found'});
    if(path==='/health'&&request.method!=='GET')return json(405,{error:'method_not_allowed'});
    try{
      const runtime=getRuntime();
      if(clock()>=runtime.endsAt)return json(503,{ok:false});
      if(path==='/health'){const ok=await runtime.health()===true;return json(ok?200:503,{ok});}
      if(await runtime.ready()!==true)return json(503,{ok:false});
      if(!path.startsWith('/v1/auth/')){
        if(!/^Bearer [A-Za-z0-9_-]{43}$/.test(request.headers.get('Authorization')??''))return json(401,{error:'authentication_required'});
        if(await runtime.budget('family')!==true)return json(429,{error:'rate_limited'});
      }
      if(path!==url.pathname)request=new Request(new URL(path,url.origin),request);
      return await runtime.handle(request);
    }catch{return json(503,{ok:false});}
  };
}
export function makeCommercialTestRuntime(env){
  const config=parseCommercialTestConfig(env);
  const pool=new pg.Pool({connectionString:config.connectionString,ssl:{rejectUnauthorized:true},enableChannelBinding:true,max:2,connectionTimeoutMillis:7000,idleTimeoutMillis:5000,statement_timeout:10000,application_name:'wifilimit-google-test'});
  pool.on('error',()=>{});
  const query=createScopedQuery(pool),budget=createCommercialTestBudget(query);
  const health=()=>verifyCommercialTestDatabase(pool,query);
  let checked=false;
  return {endsAt:config.endsAt,health,ready:async()=>checked||(checked=await health()),budget,handle:createCommercialWebHandler({query,
    webClientId:config.webClientId,allowedTesterEmail:config.allowedTesterEmail,allowAttempt:()=>budget('auth')})};
}
