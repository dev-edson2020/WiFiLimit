import { test,before,after } from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import pg from 'pg';
import { bootstrapStagingDatabase,stagingHealth } from './staging-db.mjs';
import { createStagingIdentities,createStagingAuthenticator } from './staging-auth.mjs';
import { createFamilyCommands,createFamilyHandler } from './family-api.mjs';
import { createFamilyHttpServer,createScopedQuery } from './transport.mjs';
import { createStagingWebHandler } from './staging-web.mjs';

// Must only run against the disposable local Postgres container. No hosted
// database URL, no production credentials or external interface.
let admin,pool,server,base,fixture,query;
const password=randomBytes(32).toString('base64url');
const tester=async(actor,path,body)=>{
  const res=await fetch(base+path,{method:body===undefined?'GET':'POST',
    headers:{Authorization:'Bearer '+actor.token,...(body===undefined?{}:{'Content-Type':'application/json'})},
    ...(body===undefined?{}:{body:JSON.stringify(body)})});
  return {status:res.status,body:await res.json()};
};
before(async()=>{
  if(process.env.WIFILIMIT_DISPOSABLE_POSTGRES!=='true')throw new Error('Disposable fixture required');
  admin=new pg.Client({host:'127.0.0.1',port:5432,user:'postgres',password:'wifilimit-fixture-only',database:'wifilimit_staging',ssl:false});
  await admin.connect();
  await bootstrapStagingDatabase(admin,password);
  pool=new pg.Pool({host:'127.0.0.1',port:5432,user:'family_api',password,database:'wifilimit_staging',ssl:false,max:4});
  query=createScopedQuery(pool);
  fixture=createStagingIdentities();
  const authenticate=createStagingAuthenticator(fixture);
  server=createFamilyHttpServer(createFamilyHandler({authenticate,commands:createFamilyCommands(query)}),{healthCheck:()=>stagingHealth(pool,query)});
  await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
  base='http://127.0.0.1:'+server.address().port;
});
after(async()=>{
  if(server)await new Promise(resolve=>server.close(resolve));
  if(pool)await pool.end();
  if(admin)await admin.end();
});
test('real Postgres: dedicated least-privilege login and refusal to provision twice',async()=>{
  const health=await fetch(base+'/health');assert.equal(health.status,200);
  await assert.rejects(()=>pool.query('select * from family_private.account_roles'));
  await assert.rejects(()=>query('create schema forbidden'));
  await assert.rejects(()=>bootstrapStagingDatabase(admin,password));
  const row=(await query("select current_user,rolbypassrls,rolsuper,rolcanlogin from pg_roles where rolname=current_user")).rows[0];
  assert.equal(row.current_user,'family_backend');assert.equal(row.rolbypassrls,false);assert.equal(row.rolsuper,false);assert.equal(row.rolcanlogin,false);
});
test('real HTTP and Postgres: two parents, three child profiles, four devices, double consent and family isolation',async()=>{
  const [parent,other,...devices]=fixture.clients;
  for(const actor of fixture.clients){
    assert.equal((await tester(actor,'/v1/register',{noticeVersion:'family-alpha-v1',consent:true})).status,200);
  }
  const childIds=[];
  for(const name of ['Ana teste','Lucas teste','Sofia teste']){
    const r=await tester(parent,'/v1/children/create',{displayName:name});assert.equal(r.status,201);childIds.push(r.body.childId);
  }
  const otherChild=await tester(other,'/v1/children/create',{displayName:'Outra família'});
  assert.equal(otherChild.status,201);
  const links=[];
  for(let i=0;i<devices.length;i++){
    const device=devices[i];
    const invite=await tester(parent,'/v1/pairing/invite',{});
    assert.equal(invite.status,201);
    assert.equal((await tester(parent,'/v1/pairing/approve',{inviteId:invite.body.inviteId})).status,409);
    assert.equal((await tester(device,'/v1/pairing/claim',{inviteId:invite.body.inviteId,token:invite.body.token,consent:true})).status,200);
    assert.equal((await tester(other,'/v1/pairing/approve',{inviteId:invite.body.inviteId})).status,409);
    const approved=await tester(parent,'/v1/pairing/approve',{inviteId:invite.body.inviteId});assert.equal(approved.status,200);links.push(approved.body.linkId);
    const childId=childIds[Math.min(Math.max(i-1,0),2)];
    assert.equal((await tester(parent,'/v1/children/assign',{childId,linkId:approved.body.linkId})).status,200);
    assert.equal((await tester(parent,'/v1/children/assign',{childId:otherChild.body.childId,linkId:approved.body.linkId})).status,404);
    assert.equal((await tester(device,'/v1/children')).status,403);
    const list=await tester(device,'/v1/links');assert.equal(list.body.links.length,1);assert.equal(list.body.links[0].child_id,null);
  }
  assert.equal((await tester(parent,'/v1/links')).body.links.length,4);
  assert.equal((await tester(other,'/v1/links')).body.links.length,0);
  const profiles=(await tester(parent,'/v1/children')).body.children;
  assert.deepEqual(profiles.map(p=>p.linked_devices).sort((a,b)=>a-b),[1,1,2]);
  // Two real independent transactions compete for the same expected revision.
  const rule={linkId:links[0],expectedRevision:'0',limitMinutes:120,scheduleEnabled:false,dayMask:127,startMinute:1320,endMinute:420,manualPause:true};
  const concurrent=await Promise.all([tester(parent,'/v1/policy',rule),tester(parent,'/v1/policy',rule)]);
  assert.deepEqual(concurrent.map(r=>r.status).sort(),[200,409]);
  assert.equal((await tester(other,'/v1/policy',{...rule,expectedRevision:'1'})).status,409);
  assert.equal((await tester(devices[0],'/v1/report',{linkId:links[0],appliedRevision:'1',reportSeq:'1',usedSeconds:60,status:'blocked'})).status,200);
  const state=(await tester(parent,'/v1/links')).body.links.find(l=>l.link_id===links[0]);
  assert.equal(state.revision,'1');assert.equal(state.applied_revision,'1');assert.equal(state.status,'blocked');
  assert.equal((await tester(parent,'/v1/links/revoke',{linkId:links[0]})).status,200);
  assert.equal((await tester(devices[0],'/v1/links')).body.links.length,0);
  assert.equal((await tester(devices[0],'/v1/report',{linkId:links[0],appliedRevision:'1',reportSeq:'2',usedSeconds:60,status:'blocked'})).status,409);
  assert.equal((await tester({token:'a'.repeat(43)},'/v1/links')).status,401);
});

test('real Postgres: Vercel web adapter enforces the same identity and route isolation',async()=>{
  const [parent,other,...devices]=fixture.clients;
  const runtime={endsAt:Date.parse(fixture.endsAt),health:()=>stagingHealth(pool,query),
    handle:createFamilyHandler({authenticate:createStagingAuthenticator(fixture),commands:createFamilyCommands(query)})};
  const handle=createStagingWebHandler({getRuntime:()=>runtime});
  const req=(route,actor)=>new Request('https://fixture.invalid'+route,{headers:{Authorization:'Bearer '+actor.token}});
  assert.equal((await handle(req('/health',parent))).status,200);
  const parentLinks=await handle(req('/api/index?wifilimit_route=%2Fv1%2Flinks',parent));
  assert.equal(parentLinks.status,200);
  assert.equal((await parentLinks.json()).links.length,3);
  const otherLinks=await handle(req('/v1/links',other));
  assert.equal(otherLinks.status,200);assert.deepEqual((await otherLinks.json()).links,[]);
  assert.equal((await handle(req('/v1/children',devices[1]))).status,403);
  assert.equal((await handle(req('/v1/links',{token:'a'.repeat(43)}))).status,401);
});
