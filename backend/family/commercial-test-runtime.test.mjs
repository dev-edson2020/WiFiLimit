import {test,before,after} from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {PGlite} from '@electric-sql/pglite';
import {createGoogleIdVerifier,validateVerifiedGoogleClaims} from './commercial-auth.mjs';
import {createCommercialTestBudget,bootstrapCommercialTestDatabase,validateCommercialTestDbUrl,verifyCommercialTestDatabase} from './commercial-test-db.mjs';
import {parseCommercialTestConfig,createCommercialTestWebHandler} from './commercial-test-runtime.mjs';

const now=Date.now();
const sample={FAMILY_AUTH_TEST_ENABLED:'true',FAMILY_AUTH_TEST_BEHIND_TLS:'true',FAMILY_AUTH_TEST_END_AT:new Date(now+86400000).toISOString(),
 FAMILY_AUTH_TEST_DATABASE_URL:'postgresql://family_auth_test_api:fixture@ep-fixture.neon.tech/wifilimit_auth_test?sslmode=require&channel_binding=require',
 FAMILY_AUTH_TEST_GOOGLE_WEB_CLIENT_ID:'123-fixture.apps.googleusercontent.com',FAMILY_AUTH_TEST_EMAIL:'adult@example.invalid'};
let db;
before(async()=>{
  db=new PGlite();
  await db.exec(`create role anon nologin;create role authenticated nologin;create role service_role nologin;create role family_backend nologin;create schema family_private;grant usage on schema family_private to family_backend;`);
  await db.exec(await readFile(new URL('./schema.commercial-test-limit.sql',import.meta.url),'utf8'));
  await db.exec('set role family_backend');
});
after(async()=>{if(db)await db.close()});

test('closed OAuth tester verified email is mandatory; only immutable subject and nonce leave verifier',async()=>{
  const claims={aud:sample.FAMILY_AUTH_TEST_GOOGLE_WEB_CLIENT_ID,iss:'https://accounts.google.com',sub:'fixture-sub',nonce:'a'.repeat(43),email:'ADULT@example.invalid',email_verified:true};
  const check=c=>validateVerifiedGoogleClaims(c,claims.aud,sample.FAMILY_AUTH_TEST_EMAIL);
  assert.deepEqual(check(claims),{sub:claims.sub,nonce:claims.nonce});
  for(const changes of [{email:'other@example.invalid'},{email_verified:false},{email_verified:'true'},{email:undefined},{aud:'wrong'},{iss:'https://bad.invalid'},{nonce:'bad'}])assert.equal(check({...claims,...changes}),null);
  assert.equal(await createGoogleIdVerifier(claims.aud,{allowedTesterEmail:sample.FAMILY_AUTH_TEST_EMAIL})('not.a.jwt'),null);
});
test('dedicated HTTPS runtime rejects owner, existing lab, public access and other credentials',()=>{
  const valid=parseCommercialTestConfig(sample,now);assert.equal(valid.allowedTesterEmail,sample.FAMILY_AUTH_TEST_EMAIL);
  assert.equal(new URL(valid.connectionString).search,'');
  for(const bad of [{FAMILY_AUTH_TEST_ENABLED:'false'},{FAMILY_AUTH_TEST_BEHIND_TLS:'false'},{FAMILY_AUTH_TEST_EMAIL:''},{FAMILY_AUTH_TEST_END_AT:new Date(now).toISOString()},{FAMILY_AUTH_TEST_END_AT:new Date(now+8*86400000).toISOString()},{FAMILY_AUTH_TEST_DATABASE_URL:sample.FAMILY_AUTH_TEST_DATABASE_URL.replace('wifilimit_auth_test','wifilimit_staging')},{FAMILY_AUTH_TEST_DATABASE_URL:sample.FAMILY_AUTH_TEST_DATABASE_URL.replace('family_auth_test_api','owner')},{DATABASE_URL:'fixture'},{FAMILY_STAGING_ACTORS_JSON:'fixture'},{FAMILY_AUTH_TEST_ADMIN_URL:'fixture'}])assert.throws(()=>parseCommercialTestConfig({...sample,...bad},now));
  assert.throws(()=>validateCommercialTestDbUrl(sample.FAMILY_AUTH_TEST_DATABASE_URL));
  assert.throws(()=>validateCommercialTestDbUrl(sample.FAMILY_AUTH_TEST_DATABASE_URL.replace('neon.tech','evil.invalid'),{runtime:true}));
});
test('global SQL rate limiter cannot be multiplied by instances or attacker-controlled keys',async()=>{
  const query=(q,p)=>db.query(q,p),one=createCommercialTestBudget(query),two=createCommercialTestBudget(query);
  // Avoid crossing a real UTC-minute boundary in the fixture: prefill the known current window.
  await db.query("insert into family_private.commercial_test_budget(bucket,window_start,used) values('auth',date_trunc('minute',clock_timestamp()),20)");
  let verdicts=await Promise.all(Array.from({length:8},(_,i)=>(i%2?one:two)('auth')));
  const row=(await db.query("select used,window_start=date_trunc('minute',clock_timestamp()) as current from family_private.commercial_test_budget where bucket='auth'")).rows[0];
  assert.ok(verdicts.filter(Boolean).length>=4);assert.ok(row.used<=24);
  await db.query("update family_private.commercial_test_budget set used=24,window_start=date_trunc('minute',clock_timestamp()) where bucket='auth'");
  assert.equal(await two('auth'),false); assert.equal(await one('family'),true);assert.equal(await two('unknown'),false);
  await db.query("update family_private.commercial_test_budget set window_start=clock_timestamp()-interval '2 minutes' where bucket='auth'");
  assert.equal(await two('auth'),true);
  assert.equal((await db.query("select used from family_private.commercial_test_budget where bucket='auth'")).rows[0].used,1);
  assert.equal(Number((await db.query('select count(*) as n from family_private.commercial_test_budget')).rows[0].n),2);
  await db.exec('reset role;set role authenticated');try{await assert.rejects(()=>db.query("select family_private.consume_commercial_test_budget('auth')"));}finally{await db.exec('reset role;set role family_backend')}
});
test('closed test routing fails closed for expired, unknown, unready, malformed and rate limited requests',async()=>{
  const token='a'.repeat(43);let consumed=0,ready=true,limited=false;
  const runtime={endsAt:now+1000,health:async()=>ready,ready:async()=>ready,budget:async()=>{consumed++;return !limited},handle:async req=>new Response(new URL(req.url).pathname)};
  const handler=createCommercialTestWebHandler({getRuntime:()=>runtime,clock:()=>now});
  const req=(path,headers={})=>new Request('https://fixture.invalid'+path,{headers});
  assert.equal((await handler(req('/health'))).status,200);
  assert.equal((await handler(req('/v1/links',{Origin:'https://evil.invalid'}))).status,403);
  assert.equal((await handler(req('/bad'))).status,404);
  assert.equal((await handler(req('/api/index?wifilimit_route=/v1/links&wifilimit_route=/health'))).status,404);
  assert.equal((await handler(req('/v1/links'))).status,401);assert.equal(consumed,0);
  assert.equal(await (await handler(req('/api/index?wifilimit_route=/v1/links',{Authorization:'Bearer '+token}))).text(),'/v1/links');
  assert.equal(consumed,1);limited=true;
  assert.equal((await handler(req('/v1/links',{Authorization:'Bearer '+token}))).status,429);
  ready=false;assert.equal((await handler(req('/health'))).status,503);
  assert.equal((await handler(req('/v1/auth/google/challenge'))).status,503);
  runtime.endsAt=now;assert.equal((await handler(req('/health'))).status,503);
});
test('bootstrap refuses existing lab before creating any roles',async()=>{
  const calls=[];const client={query:async sql=>{calls.push(sql);if(sql.includes('current_database'))return{rows:[{name:'wifilimit_staging'}]};return{rows:[]}}};
  await assert.rejects(()=>bootstrapCommercialTestDatabase(client,'a'.repeat(43)));assert.deepEqual(calls,['BEGIN','select current_database() as name','ROLLBACK']);
});
test('health refuses owner runtime, missing schema or role with BYPASSRLS',async()=>{
  const pool={query:async()=>({rows:[{name:'family_auth_test_api',db:'wifilimit_auth_test'}]})};
  const role={name:'family_backend',rolsuper:false,rolbypassrls:false,rolcreaterole:false,rolcreatedb:false,rolcanlogin:false};
  const scoped=(r,ready=true)=>async sql=>({rows:[sql.includes('pg_roles')?r:{ready}]});
  assert.equal(await verifyCommercialTestDatabase(pool,scoped(role)),true);
  assert.equal(await verifyCommercialTestDatabase(pool,scoped({...role,rolbypassrls:true})),false);
  assert.equal(await verifyCommercialTestDatabase(pool,scoped(role,false)),false);
  assert.equal(await verifyCommercialTestDatabase({query:async()=>({rows:[{name:'owner',db:'wifilimit_auth_test'}]})},scoped(role)),false);
});
