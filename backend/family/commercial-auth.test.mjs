import { test,before,after } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { createHash, randomBytes } from 'node:crypto';
import { withReleaseOnly } from './qa/account-deletion-fixture.mjs';
import { qaRenewalHandler } from './qa/session-renewal-fixture.mjs';
import { PGlite } from '@electric-sql/pglite';
import { createCommercialAuthHandler,createCommercialAuthStore,createGoogleIdVerifier } from './commercial-auth.mjs';
import { createFamilyCommands,createFamilyHandler } from './family-api.mjs';

let db,store,handler,family;
let renewalAllowed=true, renewalFails=false;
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
  await db.exec(await readFile(new URL('./schema.bonus.sql',import.meta.url),'utf8'));
  await db.exec(await readFile(new URL('./qa/schema.account-deletion.qa.sql',import.meta.url),'utf8'));
  await db.exec(await readFile(new URL('./qa/schema.session-renewal.qa.sql',import.meta.url),'utf8'));
  await db.exec('set role family_backend');
  const query=(sql,params)=>db.query(sql,params);
  store=createCommercialAuthStore(query);
  handler=qaRenewalHandler({query:(sql,args)=>{if(renewalFails)throw Error('fixture unavailable');return query(sql,args);},
    allowAttempt:async()=>renewalAllowed,
    handler:createCommercialAuthHandler({store,verifyGoogle:async token=>known.get(token)??null,allowAttempt:async()=>true})});
  family=withReleaseOnly({query,handler:createFamilyHandler({authenticate:store.authenticate,commands:createFamilyCommands(query)})});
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

const qaHash=value=>createHash('sha256').update(value,'ascii').digest();
async function deletionChallenge(token){
  const nonce=randomBytes(32).toString('base64url');
  assert.equal((await db.query('select family_private.qa_issue_deletion_challenge($1,$2) as issued',[qaHash(token),qaHash(nonce)])).rows[0].issued,true);
  return nonce;
}
async function qaDelete(token,sub,nonce){
  return (await db.query('select family_private.qa_delete_parent($1,$2,$3) as deleted',[qaHash(token),sub,qaHash(nonce)])).rows[0].deleted;
}

test('account deletion requires matching verified parent and fresh nonce; purges only that family',async()=>{
  const f=await pairedBlocked('delete-own'), other=await pairedBlocked('delete-unrelated');
  const actor=await store.authenticate(f.parent.token);
  const device=await store.authenticate(f.deviceToken);
  const child=await api('/v1/children/create',f.parent.token,{displayName:'Perfil fictício a remover'});
  assert.equal(child.status,201);
  assert.equal((await api('/v1/children/assign',f.parent.token,{childId:child.data.childId,linkId:f.linkId})).status,200);
  await db.query("insert into family_private.daily_grants(link_id,request_id,grant_day,minutes,revision) values ($1,gen_random_uuid(),current_date,15,2)",[f.linkId]);
  assert.equal((await db.query('select 1 from family_private.daily_grants where link_id=$1',[f.linkId])).rows.length,1);
  const second=await login('google-fixture-delete-own'); // parallel adult session
  const expired=await deletionChallenge(f.parent.token);
  await db.query("update family_private.qa_deletion_challenges set expires_at=clock_timestamp()-interval '1 second' where digest=$1",[qaHash(expired)]);
  assert.equal(await qaDelete(f.parent.token,'google-fixture-delete-own',expired),false);
  const loginNonce=await challenge();
  assert.equal(await qaDelete(f.parent.token,'google-fixture-delete-own',loginNonce),false);
  const replaced=await deletionChallenge(f.parent.token);
  const nonce=await deletionChallenge(f.parent.token);
  assert.equal(await qaDelete(f.parent.token,'google-fixture-delete-own',replaced),false);
  assert.equal(await qaDelete(second.token,'google-fixture-delete-own',nonce),false);
  assert.equal(await qaDelete(other.parent.token,'google-fixture-delete-own',nonce),false);
  assert.equal(await qaDelete(f.deviceToken,'google-fixture-delete-own',nonce),false);
  assert.equal(await qaDelete(f.parent.token,'google-fixture-delete-own','not-issued'),false);
  assert.equal(await qaDelete(f.parent.token,'google-fixture-delete-own',nonce),true);
  // Replay and both old adult sessions leave no authenticated access.
  assert.equal(await qaDelete(f.parent.token,'google-fixture-delete-own',nonce),false);
  assert.equal(await store.authenticate(f.parent.token),null);
  assert.equal(await store.authenticate(second.token),null);
  assert.equal(await store.authenticate(f.deviceToken),null);
  for(const [table,column,value] of [
    ['family_private.account_roles','uid',actor.uid],
    ['family_private.parents','uid',actor.uid],
    ['family_private.google_parent_accounts','parent_uid',actor.uid],
    ['family_private.child_profiles','parent_uid',actor.uid],
    ['family_private.invites','parent_uid',actor.uid],
    ['public.family_links','parent_uid',actor.uid],
    ['public.family_policies','link_id',f.linkId],
    ['public.family_device_status','link_id',f.linkId],
    ['family_private.daily_grants','link_id',f.linkId],
    ['family_private.devices','uid',device.uid],
    ['family_private.account_roles','uid',device.uid],
    ['family_private.commercial_sessions','uid',device.uid],
  ]) assert.equal(Number((await db.query('select count(*) as n from '+table+' where '+column+'=$1',[value])).rows[0].n),0,table);
  assert.deepEqual(await api('/v1/links',f.deviceToken),{status:200,data:{links:[]}});
  assert.equal((await api('/v1/links',f.parent.token)).status,401);
  assert.equal((await api('/v1/children',f.deviceToken)).status,401);
  assert.equal((await api('/v1/register',f.deviceToken,{consent:true,noticeVersion:'family-alpha-v1'})).status,401);
  assert.equal((await api('/v1/report',f.deviceToken,f.report)).status,401);
  assert.equal((await send('/v1/auth/renew',{},f.deviceToken)).status,401);
  assert.equal((await api('/v1/links',other.deviceToken)).data.links[0].link_id,other.linkId);
  assert.equal((await api('/v1/links',other.parent.token)).data.links[0].manual_pause,true);
  const newLogin=await login('google-fixture-delete-own');
  assert.notEqual((await store.authenticate(newLogin.token)).uid,actor.uid);
  assert.deepEqual(await api('/v1/links',newLogin.token),{status:200,data:{links:[]}});
});

test('release-only grant stores only a digest, expires within 24h, and is inaccessible to clients',async()=>{
  const f=await pairedBlocked('delete-expiry');
  const nonce=await deletionChallenge(f.parent.token);
  assert.equal(await qaDelete(f.parent.token,'google-fixture-delete-expiry',nonce),true);
  const q=await db.query('select digest,expires_at,extract(epoch from expires_at-clock_timestamp()) as seconds from family_private.qa_release_only where digest=$1',[qaHash(f.deviceToken)]);
  assert.equal(q.rows.length,1);
  assert.ok(Number(q.rows[0].seconds)>0 && Number(q.rows[0].seconds)<=86400);
  assert.deepEqual(await api('/v1/links',f.deviceToken),{status:200,data:{links:[]}});
  await db.exec('reset role; set role authenticated;');
  try{
    await assert.rejects(()=>db.query('select * from family_private.qa_release_only'));
    await assert.rejects(()=>db.query('select family_private.qa_release_only_valid($1)',[qaHash(f.deviceToken)]));
  }finally{await db.exec('reset role;')}
  await db.query("update family_private.qa_release_only set expires_at=clock_timestamp()-interval '1 second' where digest=$1",[qaHash(f.deviceToken)]);
  await db.exec('set role family_backend');
  assert.equal((await api('/v1/links',f.deviceToken)).status,401);
  assert.ok(Number((await db.query('select family_private.qa_purge_release_only() as n')).rows[0].n)>=1);
  assert.equal((await db.query('select 1 from family_private.qa_release_only where digest=$1',[qaHash(f.deviceToken)])).rows.length,0);
});

test('device subsequently linked to another family keeps its active identity and policy',async()=>{
  const f=await pairedBlocked('delete-old-link');
  const other=await login('google-fixture-keep-active');
  assert.equal((await api('/v1/links/revoke',f.parent.token,{linkId:f.linkId})).status,200);
  const invite=await api('/v1/pairing/invite',other.token,{});
  assert.equal(invite.status,201);
  assert.equal((await api('/v1/pairing/claim',f.deviceToken,{inviteId:invite.data.inviteId,token:invite.data.token,consent:true})).status,200);
  assert.equal((await api('/v1/pairing/approve',other.token,{inviteId:invite.data.inviteId})).status,200);
  const link=(await api('/v1/links',f.deviceToken)).data.links[0].link_id;
  assert.equal((await api('/v1/policy',other.token,{...f.policy,linkId:link})).status,200);
  assert.equal(await qaDelete(f.parent.token,'google-fixture-delete-old-link',await deletionChallenge(f.parent.token)),true);
  assert.ok(await store.authenticate(f.deviceToken));
  assert.equal((await api('/v1/links',f.deviceToken)).data.links[0].link_id,link);
  assert.equal((await api('/v1/links',other.token)).data.links[0].manual_pause,true);
  assert.equal((await db.query('select 1 from family_private.qa_release_only where digest=$1',[qaHash(f.deviceToken)])).rows.length,0);
});

const newOpaque=()=>randomBytes(32).toString('base64url');
test('renewal recovers lost response only using the same pair; old token no longer authenticates',async()=>{
  const f=await login('google-fixture-renew-safe'), candidate=newOpaque();
  const identity=await store.authenticate(f.token);
  const first=await send('/v1/auth/renew-safe',{candidate},f.token);
  assert.equal(first.status,200);
  assert.equal(first.data.role,'parent');
  assert.equal(await store.authenticate(f.token),null);
  assert.equal((await api('/v1/links',f.token)).status,401);
  assert.equal((await send('/v1/auth/renew-safe',{candidate:newOpaque()},f.token)).status,401);
  // Simulate loss of the successful response. Client had persisted candidate.
  const retry=await send('/v1/auth/renew-safe',{candidate},f.token);
  assert.deepEqual(retry,first);
  assert.deepEqual(await send('/v1/auth/session-status',{},candidate),first);
  assert.deepEqual(await store.authenticate(candidate),identity);
  assert.equal((await send('/v1/auth/session-status',{},f.token)).status,401);
  const next=newOpaque();
  assert.equal((await send('/v1/auth/renew-safe',{candidate:next},candidate)).status,200);
  assert.equal((await send('/v1/auth/renew-safe',{candidate},f.token)).status,401);
  assert.equal((await send('/v1/auth/session-status',{},candidate)).status,401);
  assert.equal((await send('/v1/auth/logout',{},next)).status,200);
  assert.equal((await send('/v1/auth/renew-safe',{candidate:next},candidate)).status,401);
});
test('expired receipt permits status recovery only via still-active candidate',async()=>{
  const f=await login('google-fixture-renew-expiry'),candidate=newOpaque();
  const proof=await send('/v1/auth/renew-safe',{candidate},f.token);
  assert.equal(proof.status,200);
  await db.exec('reset role');
  await db.query("update family_private.qa_rotation_receipts set expires_at=clock_timestamp()-interval '1 second' where old_digest=$1",[qaHash(f.token)]);
  await db.exec('set role family_backend');
  assert.equal((await send('/v1/auth/renew-safe',{candidate},f.token)).status,401);
  assert.deepEqual(await send('/v1/auth/session-status',{},candidate),proof);
  assert.equal((await send('/v1/auth/logout',{},candidate)).status,200);
  assert.equal((await send('/v1/auth/session-status',{},candidate)).status,401);
});
test('renewal failures do not mutate live identity; collision and invalid candidate denied',async()=>{
  const f=await login('google-fixture-renew-errors'), other=await login('google-fixture-collision');
  const candidate=newOpaque();
  renewalAllowed=false;
  try{assert.equal((await send('/v1/auth/renew-safe',{candidate},f.token)).status,429);}
  finally{renewalAllowed=true;}
  renewalFails=true;
  try{assert.equal((await send('/v1/auth/renew-safe',{candidate},f.token)).status,503);}
  finally{renewalFails=false;}
  assert.equal((await send('/v1/auth/renew-safe',{candidate:other.token},f.token)).status,401);
  assert.equal((await send('/v1/auth/renew-safe',{candidate:f.token},f.token)).status,400);
  assert.equal((await send('/v1/auth/renew-safe',{candidate:'A'.repeat(42)+'B'},f.token)).status,400);
  assert.ok(await store.authenticate(f.token));
  assert.ok(await store.authenticate(other.token));
  assert.equal((await send('/v1/auth/renew-safe',{candidate},f.token)).status,200);
  await db.exec('reset role; set role authenticated;');
  try{await assert.rejects(()=>db.query('select * from family_private.qa_rotation_receipts'));}
  finally{await db.exec('reset role; set role family_backend;');}
});
test('device renewal preserves role and expired session cannot be resurrected',async()=>{
  const f=await pairedBlocked('renew-device');
  const candidate=newOpaque();
  assert.equal((await send('/v1/auth/renew-safe',{candidate},f.deviceToken)).data.role,'device');
  assert.equal((await api('/v1/links',candidate)).data.links[0].link_id,f.linkId);
  assert.equal((await api('/v1/children',candidate)).status,403);
  await db.query("update family_private.commercial_sessions set expires_at=clock_timestamp()-interval '1 second' where digest=$1",[qaHash(candidate)]);
  assert.equal((await send('/v1/auth/renew-safe',{candidate},f.deviceToken)).status,401);
  assert.equal((await send('/v1/auth/session-status',{},candidate)).status,401);
});
