import {test,before,after} from 'node:test';
import assert from 'node:assert/strict';
import {randomBytes,randomUUID} from 'node:crypto';
import pg from 'pg';
import {bootstrapCommercialTestDatabase,createCommercialTestBudget,verifyCommercialTestDatabase,LOGIN,DB} from './commercial-test-db.mjs';
import {createScopedQuery} from './transport.mjs';
import {createCommercialTestWebHandler} from './commercial-test-runtime.mjs';
import {createCommercialWebHandler} from './commercial-web.mjs';
import {createCommercialAuthHandler,createCommercialAuthStore} from './commercial-auth.mjs';
import {createFamilyCommands,createFamilyHandler} from './family-api.mjs';

let admin,pool,query,budget,handler;
before(async()=>{
  if(process.env.WIFILIMIT_DISPOSABLE_POSTGRES!=='true')throw new Error('Disposable local PostgreSQL fixture required');
  const base={host:'127.0.0.1',port:5432,database:DB,ssl:false};
  admin=new pg.Client({...base,user:'postgres',password:'wifilimit-fixture-only'});await admin.connect();
  const password=randomBytes(32).toString('base64url');await bootstrapCommercialTestDatabase(admin,password);
  pool=new pg.Pool({...base,user:LOGIN,password,max:8});query=createScopedQuery(pool);budget=createCommercialTestBudget(query);
  const handle=createCommercialWebHandler({query,webClientId:'123-fixture.apps.googleusercontent.com',allowedTesterEmail:'adult@example.invalid',allowAttempt:()=>budget('auth')});
  const health=()=>verifyCommercialTestDatabase(pool,query);
  handler=createCommercialTestWebHandler({getRuntime:()=>({endsAt:Date.now()+10000,health,ready:health,budget,handle})});
});
after(async()=>{if(pool)await pool.end();if(admin)await admin.end()});
const post=(path,body)=>new Request('https://fixture.invalid'+path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
test('Postgres real: bootstrap, scoped login, and isolation',async()=>{
  assert.equal(await verifyCommercialTestDatabase(pool,query),true);
  await assert.rejects(()=>bootstrapCommercialTestDatabase(admin,'a'.repeat(43)));
  await assert.rejects(()=>pool.query('select * from family_private.commercial_sessions'));
  await assert.rejects(()=>query('create schema forbidden'));
  assert.equal((await handler(new Request('https://fixture.invalid/health'))).status,200);
  assert.equal((await handler(post('/v1/auth/google/challenge',{}))).status,200);
  assert.equal((await handler(post('/v1/auth/google',{idToken:'invalid',consent:true}))).status,401);
});
test('Postgres real: concurrent instances enforce finite global budget and separate family class',async()=>{
  // Avoid straddling the minute boundary while asserting exact counts.
  const seconds=Number((await admin.query("select extract(second from clock_timestamp()) as seconds")).rows[0].seconds);
  if(seconds>56)await new Promise(resolve=>setTimeout(resolve,Math.ceil((60-seconds)*1000)+100));
  await admin.query("update family_private.commercial_test_budget set used=24,window_start=date_trunc('minute',clock_timestamp()) where bucket='auth'");
  const results=await Promise.all(Array.from({length:12},()=>budget('auth')));
  assert.equal(results.filter(Boolean).length,0);
  await admin.query("update family_private.commercial_test_budget set used=20,window_start=date_trunc('minute',clock_timestamp()) where bucket='auth'");
  const verdicts=await Promise.all(Array.from({length:12},()=>budget('auth')));
  assert.equal(verdicts.filter(Boolean).length,4);
  assert.equal(await budget('family'),true);
  const row=(await admin.query("select used from family_private.commercial_test_budget where bucket='auth'")).rows[0];assert.equal(row.used,24);
  assert.equal((await handler(post('/v1/auth/google/challenge',{}))).status,429);
});


test('Closed test runtime: Google fixture, QR approval, daily extra time and device confirmation',async()=>{
  // New disposable adult identity; no external Google requests or production data.
  await admin.query('delete from family_private.commercial_test_budget');
  const store=createCommercialAuthStore(query);
  const auth=createCommercialAuthHandler({store,allowAttempt:()=>budget('auth'),verifyGoogle:async token=>{
    const nonce=/^fixture-assertion-([A-Za-z0-9_-]{43})$/.exec(token)?.[1];
    return nonce?{sub:'fixture-'+nonce,nonce}:null;
  }});
  const family=createFamilyHandler({authenticate:store.authenticate,commands:createFamilyCommands(query)});
  const runtime=createCommercialTestWebHandler({getRuntime:()=>({
    endsAt:Date.now()+60000,ready:()=>verifyCommercialTestDatabase(pool,query),budget,
    handle:request=>new URL(request.url).pathname.startsWith('/v1/auth/')?auth(request):family(request)
  })});
  async function send(path,body=null,token=null){
    const response=await runtime(new Request('https://fixture.invalid'+path,{
      method:body===null?'GET':'POST',headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},
      ...(body===null?{}:{body:JSON.stringify(body)})
    }));
    return {status:response.status,body:await response.json()};
  }
  async function login(){
    const challenge=await send('/v1/auth/google/challenge',{});
    assert.equal(challenge.status,200);
    const result=await send('/v1/auth/google',{idToken:'fixture-assertion-'+challenge.body.nonce,consent:true});
    assert.equal(result.status,200);return result.body.sessionToken;
  }
  const parent=await login(),other=await login();
  const invite=await send('/v1/pairing/invite',{},parent);assert.equal(invite.status,201);
  const child=await send('/v1/auth/device/claim',{inviteId:invite.body.inviteId,token:invite.body.token,consent:true});
  assert.equal(child.status,201);const device=child.body.sessionToken;
  assert.equal(child.body.pendingParentApproval,true);
  assert.deepEqual((await send('/v1/links',null,device)).body.links,[]);
  const approved=await send('/v1/pairing/approve',{inviteId:invite.body.inviteId},parent);assert.equal(approved.status,200);
  const linkId=approved.body.linkId;
  const policy=await send('/v1/policy',{linkId,expectedRevision:'0',limitMinutes:120,scheduleEnabled:false,dayMask:127,startMinute:0,endMinute:0,manualPause:true},parent);
  assert.equal(policy.status,200);
  assert.equal(policy.body.revision,'1');
  const zone='America/Sao_Paulo',day=new Intl.DateTimeFormat('sv-SE',{timeZone:zone}).format(new Date());
  const report={linkId,appliedRevision:'1',reportSeq:'1',usedSeconds:7200,status:'blocked',zone,day,extraMinutes:0};
  const grant={linkId,expectedRevision:'1',requestId:randomUUID(),day,minutes:30};
  assert.equal((await send('/v1/bonus',grant,parent)).status,409);
  assert.equal((await send('/v1/report-clock',report,device)).status,200);
  assert.equal((await send('/v1/bonus',grant,device)).status,403);
  assert.equal((await send('/v1/bonus',grant,other)).status,409);
  const first=await send('/v1/bonus',grant,parent);assert.equal(first.status,200);assert.equal(first.body.revision,'2');
  assert.equal((await send('/v1/bonus',grant,parent)).body.revision,'2');
  const state=(await send('/v1/links',null,device)).body.links[0];
  assert.equal(state.bonus_capable,true);assert.equal(state.bonus_minutes,30);assert.equal(state.limit_minutes,120);assert.equal(state.manual_pause,true);
  assert.equal((await send('/v1/report-clock',{...report,appliedRevision:'2',reportSeq:'2',extraMinutes:30},device)).status,200);
  const confirmed=(await send('/v1/links',null,parent)).body.links[0];
  assert.equal(confirmed.applied_revision,'2');assert.equal(confirmed.status,'blocked');
  assert.equal((await send('/v1/links/revoke',{linkId},parent)).status,200);
  assert.deepEqual((await send('/v1/links',null,device)).body.links,[]);
  assert.equal((await send('/v1/bonus',grant,parent)).status,409);
  await assert.rejects(()=>pool.query('select * from family_private.daily_grants'));
});

test('Closed test runtime: safe session renewal, response retry, concurrent contenders and revocation',async()=>{
  await admin.query('delete from family_private.commercial_test_budget');
  const store=createCommercialAuthStore(query);
  const auth=createCommercialAuthHandler({store,allowAttempt:()=>budget('auth'),verifyGoogle:async token=>{
    const nonce=/^fixture-renew-([A-Za-z0-9_-]{43})$/.exec(token)?.[1];
    return nonce?{sub:'renew-'+nonce,nonce}:null;
  }});
  const family=createFamilyHandler({authenticate:store.authenticate,commands:createFamilyCommands(query)});
  const runtime=createCommercialTestWebHandler({getRuntime:()=>({endsAt:Date.now()+60000,
    ready:()=>verifyCommercialTestDatabase(pool,query),budget,
    handle:request=>new URL(request.url).pathname.startsWith('/v1/auth/')?auth(request):family(request)})});
  const send=async(path,body=null,token=null)=>{
    const response=await runtime(new Request('https://fixture.invalid'+path,{method:body===null?'GET':'POST',
      headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},
      ...(body===null?{}:{body:JSON.stringify(body)})}));
    return {status:response.status,body:await response.json()};
  };
  async function login(){
    const challenge=await send('/v1/auth/google/challenge',{});assert.equal(challenge.status,200);
    const result=await send('/v1/auth/google',{idToken:'fixture-renew-'+challenge.body.nonce,consent:true});
    assert.equal(result.status,200);return result.body.sessionToken;
  }
  const old=await login(), other=await login();const candidate=randomBytes(32).toString('base64url');
  assert.equal((await send('/v1/auth/renew-safe',{candidate:old},old)).status,400);
  const expectedActor=await store.authenticate(old);
  const first=await send('/v1/auth/renew-safe',{candidate},old);assert.equal(first.status,200);
  assert.equal(first.body.role,'parent');assert.equal(typeof first.body.expiresAt,'string');
  assert.equal(Object.hasOwn(first.body,'sessionToken'),false);
  assert.equal((await send('/v1/links',null,old)).status,401);
  assert.deepEqual(await store.authenticate(candidate),expectedActor);
  const concurrent=await Promise.all([send('/v1/auth/renew-safe',{candidate},old),
    send('/v1/auth/renew-safe',{candidate},old),send('/v1/auth/renew-safe',{candidate:randomBytes(32).toString('base64url')},old)]);
  assert.deepEqual(concurrent[0],first);assert.deepEqual(concurrent[1],first);assert.equal(concurrent[2].status,401);
  assert.deepEqual((await send('/v1/auth/session-status',{},candidate)).body,first.body);
  assert.equal((await send('/v1/auth/session-status',{},old)).status,401);
  assert.equal((await send('/v1/auth/renew-safe',{candidate},other)).status,401);
  assert.ok(await store.authenticate(other));
  await admin.query("update family_private.session_rotation_receipts set expires_at=clock_timestamp()-interval '1 second'");
  assert.equal((await send('/v1/auth/renew-safe',{candidate},old)).status,401);
  assert.deepEqual((await send('/v1/auth/session-status',{},candidate)).body,first.body);
  assert.equal((await send('/v1/auth/logout',{},candidate)).status,200);
  assert.equal((await send('/v1/auth/session-status',{},candidate)).status,401);
  assert.ok(await store.authenticate(other));
  await assert.rejects(()=>pool.query('select * from family_private.session_rotation_receipts'));
});
