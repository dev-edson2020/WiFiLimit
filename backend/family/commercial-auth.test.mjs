import { test,before,after } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { PGlite } from '@electric-sql/pglite';
import { createCommercialAuthHandler,createCommercialAuthStore,createGoogleIdVerifier } from './commercial-auth.mjs';
import { createFamilyCommands,createFamilyHandler } from './family-api.mjs';

let db,store,handler,family;
const known=new Map();
const req=(path,value,token=null)=>new Request('https://fixture.invalid'+path,{
  method:'POST',headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},body:JSON.stringify(value)
});
const send=async(path,value,token=null)=>{
  const response=await handler(req(path,value,token));
  return {status:response.status,data:await response.json()};
};
const challenge=async()=>{
  const r=await send('/v1/auth/google/challenge',{});
  assert.equal(r.status,200);
  assert.equal(r.data.expiresInSeconds,300);
  return r.data.nonce;
};
const login=async(sub)=>{
  const nonce=await challenge();
  const idToken='fixture-assertion-'+nonce;
  known.set(idToken,{sub,nonce});
  const result=await send('/v1/auth/google',{idToken,consent:true});
  assert.equal(result.status,200);
  assert.equal(result.data.role,'parent');
  assert.match(result.data.sessionToken,/^[A-Za-z0-9_-]{43}$/);
  return {token:result.data.sessionToken,idToken};
};
const api=async(path,token,value=null)=>{
  const response=await family(value===null?new Request('https://fixture.invalid'+path,{headers:{Authorization:'Bearer '+token}}):req(path,value,token));
  return {status:response.status,data:await response.json()};
};

before(async()=>{
  db=new PGlite();
  await db.exec(`
    create role anon nologin;
    create role authenticated nologin;
    create role service_role nologin bypassrls;
    create role family_backend nologin nobypassrls;
    create schema auth;
    create function auth.uid() returns uuid language sql stable as
      $$select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
    grant usage on schema auth to authenticated,family_backend;
    grant execute on function auth.uid() to authenticated,family_backend;
  `);
  await db.exec(await readFile(new URL('./schema.prototype.sql',import.meta.url),'utf8'));
  await db.exec(await readFile(new URL('./schema.commercial-auth.sql',import.meta.url),'utf8'));
  await db.exec('set role family_backend');
  const query=(sql,params)=>db.query(sql,params);
  store=createCommercialAuthStore(query);
  handler=createCommercialAuthHandler({store,verifyGoogle:async token=>known.get(token)??null,allowAttempt:async()=>true});
  family=createFamilyHandler({authenticate:store.authenticate,commands:createFamilyCommands(query)});
});
after(async()=>{if(db)await db.close();});

test('requires real verifier configuration and explicit abuse limiter',async()=>{
  assert.throws(()=>createGoogleIdVerifier('not-a-web-id'));
  assert.throws(()=>createCommercialAuthHandler({store,verifyGoogle:async()=>null}));
  const limited=createCommercialAuthHandler({store,verifyGoogle:async()=>null,allowAttempt:async()=>false});
  assert.equal((await limited(req('/v1/auth/google/challenge',{}))).status,429);
  const verifier=createGoogleIdVerifier('123-fixture.apps.googleusercontent.com');
  assert.equal(await verifier('not.a.jwt'),null);
});
test('Google subject maps one parent; single-use nonce and signed-assertion boundary',async()=>{
  const f=await login('google-sub-fixture-one');
  const actor=await store.authenticate(f.token);
  const g=await login('google-sub-fixture-one');
  const h=await login('google-sub-fixture-two');
  assert.equal(actor.kind,'parent');
  assert.equal((await store.authenticate(g.token)).uid,actor.uid);
  assert.notEqual((await store.authenticate(h.token)).uid,actor.uid);
  assert.equal((await send('/v1/auth/google',{idToken:f.idToken,consent:true})).status,401);
  assert.equal((await send('/v1/auth/google',{idToken:'unverified-assertion',consent:true})).status,401);
  assert.equal((await send('/v1/auth/google',{idToken:g.idToken,consent:false})).status,400);
});
test('device needs valid one-use QR and parent approval; no orphan device on invalid invite',async()=>{
  const p=await login('google-sub-fixture-qr');
  const invitation=await api('/v1/pairing/invite',p.token,{});
  assert.equal(invitation.status,201);
  const {inviteId,token}=invitation.data;
  const count=async()=>Number((await db.query("select count(*) as n from family_private.devices")).rows[0].n);
  const initially=await count();
  assert.equal((await send('/v1/auth/device/claim',{inviteId,token:'A'.repeat(32),consent:true})).status,409);
  assert.equal(await count(),initially);
  assert.equal((await send('/v1/auth/device/claim',{inviteId,token,consent:false})).status,400);
  const d=await send('/v1/auth/device/claim',{inviteId,token,consent:true});
  assert.equal(d.status,201);assert.equal(d.data.pendingParentApproval,true);
  assert.equal(await count(),initially+1);
  assert.equal((await api('/v1/links',d.data.sessionToken)).data.links.length,0);
  assert.equal((await send('/v1/auth/device/claim',{inviteId,token,consent:true})).status,409);
  assert.equal(await count(),initially+1);
  assert.equal((await api('/v1/children',d.data.sessionToken)).status,403);
  const other=await login('google-sub-fixture-other');
  assert.equal((await api('/v1/pairing/approve',other.token,{inviteId})).status,409);
  assert.equal((await api('/v1/pairing/approve',p.token,{inviteId})).status,200);
  const list=await api('/v1/links',d.data.sessionToken);
  assert.equal(list.data.links.length,1);
  assert.equal(list.data.links[0].role,'device');
});
test('session rotation invalidates old token and revoke is idempotent',async()=>{
  const f=await login('google-sub-fixture-renew');
  const renewed=await send('/v1/auth/renew',{},f.token);
  assert.equal(renewed.status,200);
  assert.notEqual(f.token,renewed.data.sessionToken);
  assert.equal(await store.authenticate(f.token),null);
  assert.equal((await send('/v1/auth/renew',{},f.token)).status,401);
  assert.ok(await store.authenticate(renewed.data.sessionToken));
  assert.equal((await send('/v1/auth/logout',{},renewed.data.sessionToken)).status,200);
  assert.equal(await store.authenticate(renewed.data.sessionToken),null);
  assert.equal((await send('/v1/auth/logout',{},renewed.data.sessionToken)).status,200);
});
test('expired nonce and session fail closed; private auth tables not readable by client roles',async()=>{
  const nonce=await challenge(),idToken='fixture-expired-'+nonce;
  known.set(idToken,{sub:'google-expired-fixture',nonce});
  await db.query("update family_private.google_challenges set expires_at=clock_timestamp()-interval '1 minute'");
  assert.equal((await send('/v1/auth/google',{idToken,consent:true})).status,401);
  const f=await login('google-session-expired-fixture');
  const actor=await store.authenticate(f.token);
  await db.query("update family_private.commercial_sessions set expires_at=clock_timestamp()-interval '1 minute' where uid=$1",[actor.uid]);
  assert.equal(await store.authenticate(f.token),null);
  assert.equal((await send('/v1/auth/renew',{},f.token)).status,401);
  await db.exec('reset role; set role authenticated;');
  try { await assert.rejects(()=>db.query('select * from family_private.commercial_sessions')); }
  finally {await db.exec('reset role; set role family_backend;');}
});

// Contract for safe unlinking: this is not an account deletion implementation.
// The child must still be able to observe an authenticated empty list.
async function pairedBlocked(label){
  const parent=await login('google-fixture-'+label);
  const invite=await api('/v1/pairing/invite',parent.token,{});
  assert.equal(invite.status,201);
  const {inviteId,token}=invite.data;
  const child=await send('/v1/auth/device/claim',{inviteId,token,consent:true});
  assert.equal(child.status,201);
  const deviceToken=child.data.sessionToken;
  assert.equal((await api('/v1/pairing/approve',parent.token,{inviteId})).status,200);
  const linkId=(await api('/v1/links',deviceToken)).data.links[0].link_id;
  const policy={linkId,expectedRevision:'0',limitMinutes:120,scheduleEnabled:false,dayMask:127,startMinute:1320,endMinute:420,manualPause:true};
  assert.equal((await api('/v1/policy',parent.token,policy)).status,200);
  const report={linkId,appliedRevision:'1',reportSeq:'1',usedSeconds:120,status:'blocked'};
  assert.equal((await api('/v1/report',deviceToken,report)).status,200);
  return {parent,deviceToken,linkId,policy,report};
}
test('parent unlink preserves child authentication long enough to observe empty links; stale commands rejected',async()=>{
  const f=await pairedBlocked('release-visible');
  assert.equal((await api('/v1/links',f.deviceToken)).data.links[0].manual_pause,true);
  const stranger=await login('google-fixture-stranger-release');
  assert.equal((await api('/v1/links/revoke',stranger.token,{linkId:f.linkId})).status,404);
  assert.equal((await api('/v1/links/revoke',f.parent.token,{linkId:f.linkId})).status,200);
  assert.deepEqual(await api('/v1/links',f.deviceToken),{status:200,data:{links:[]}});
  assert.deepEqual(await api('/v1/links',f.parent.token),{status:200,data:{links:[]}});
  assert.equal((await api('/v1/policy',f.parent.token,{...f.policy,expectedRevision:'1'})).status,409);
  assert.equal((await api('/v1/report',f.deviceToken,{...f.report,reportSeq:'2'})).status,409);
});
test('session revoked first returns 401 instead of authenticated release signal',async()=>{
  const f=await pairedBlocked('release-order');
  // Synthetic session only: demonstrates why deletion must not start here.
  assert.equal(await store.revoke(f.deviceToken),true);
  assert.equal((await api('/v1/links/revoke',f.parent.token,{linkId:f.linkId})).status,200);
  assert.deepEqual(await api('/v1/links',f.deviceToken),{status:401,data:{error:'authentication_required'}});
});
