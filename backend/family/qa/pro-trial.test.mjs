import {test,before,after} from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {createHash,randomUUID} from 'node:crypto';
import {PGlite} from '@electric-sql/pglite';
import {createCommercialAuthHandler,createCommercialAuthStore} from '../commercial-auth.mjs';
import {createCommercialFamilyHandler} from '../commercial-web.mjs';
const origin='https://privacy.fixture.invalid', known=new Map();
const hash=v=>createHash('sha256').update(v,'ascii').digest();
let db,auth,family,store;
const nonceAssertion=(sub,nonce)=>{const token='fixture-signed-'+randomUUID();known.set(token,{sub,nonce});return token;};
const verifyGoogle=async token=>known.get(token)??null;
const headers=(token=null,webOrigin=null)=>({'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{}),...(webOrigin?{Origin:webOrigin}:{})});
const send=async(handler,path,body=null,token=null,webOrigin=null)=>{
  const r=await handler(new Request(origin+path,{method:body===null?'GET':'POST',headers:headers(token,webOrigin),
    ...(body===null?{}:{body:JSON.stringify(body)})}));
  return {status:r.status,body:await r.json()};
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
  for(const name of ['../schema.prototype.sql','../schema.commercial-auth.sql','../schema.bonus.sql',
    '../schema.session-renewal.sql','../schema.account-deletion.sql','schema.pro-trial.qa.sql'])
    await db.exec(await readFile(new URL(name,import.meta.url),'utf8'));
  await db.exec('set role family_backend');
  const query=(sql,params)=>db.query(sql,params);store=createCommercialAuthStore(query);
  auth=createCommercialAuthHandler({store,verifyGoogle,allowAttempt:async()=>true});
  family=createCommercialFamilyHandler(query,store);
});
after(async()=>{if(db)await db.close()});
async function login(sub){
  const c=await send(auth,'/v1/auth/google/challenge',{});assert.equal(c.status,200);
  const r=await send(auth,'/v1/auth/google',{idToken:nonceAssertion(sub,c.body.nonce),consent:true});
  assert.equal(r.status,200);return r.body.sessionToken;
}
async function pair(parent){
  const invite=await send(family,'/v1/pairing/invite',{},parent);assert.equal(invite.status,201);
  const child=await send(auth,'/v1/auth/device/claim',{inviteId:invite.body.inviteId,token:invite.body.token,consent:true});
  assert.equal(child.status,201);
  const device=child.body.sessionToken;
  const linked=await send(family,'/v1/pairing/approve',{inviteId:invite.body.inviteId},parent);assert.equal(linked.status,200);
  const linkId=linked.body.linkId;
  assert.equal((await send(family,'/v1/policy',{linkId,expectedRevision:'0',limitMinutes:120,scheduleEnabled:false,dayMask:127,
    startMinute:0,endMinute:0,manualPause:true},parent)).status,200);
  return {device,linkId};
}

const trial=async(token,accept=false)=>(await db.query('select family_private.qa_trial($1,$2) as result',[hash(token),accept])).rows[0].result;
const report=async({device,linkId})=>send(family,'/v1/report',{linkId,appliedRevision:'1',reportSeq:'1',usedSeconds:0,status:'paused'},device);
test('requires authenticated adult, explicit choice and own current policy acknowledgement',async()=>{
  const parent=await login('trial-owner'),other=await login('trial-other');
  const child=await pair(parent);
  assert.equal(await trial(child.device,true),null);
  assert.equal(await trial('invalid-session',true),null);
  assert.equal((await trial(parent,true)).trialUsed,false);
  assert.equal((await report(child)).status,200);
  assert.equal((await trial(other,true)).tier,'FREE');
  assert.equal((await trial(parent,false)).trialUsed,false);
  const accepted=await trial(parent,true);
  assert.equal(accepted.tier,'TRIAL');
  assert.equal(Date.parse(accepted.expiresAt)-Date.parse(accepted.startedAt),604800000);
  const again=await trial(await login('trial-owner'),true);
  assert.equal(again.startedAt,accepted.startedAt);
  assert.equal(again.expiresAt,accepted.expiresAt);
});
test('expired trial cannot renew; deletion erases trial instead of retaining identifiers',async()=>{
  const parent=await login('trial-expired'), child=await pair(parent);
  assert.equal((await report(child)).status,200);
  assert.equal((await trial(parent,true)).tier,'TRIAL');
  const actor=await store.authenticate(parent);
  await db.exec('reset role');
  try {
    await db.query("update family_private.qa_pro_trials set (started_at,expires_at)=(current_timestamp-interval '168 hours',current_timestamp) where parent_uid=$1",[actor.uid]);
  } finally {await db.exec('set role family_backend')}
  const expired=await trial(parent,true);
  assert.equal(expired.tier,'FREE');assert.equal(expired.trialUsed,true);
  assert.equal((await trial(parent,true)).expiresAt,expired.expiresAt);
  // Expiration must not affect a current family control.
  const status=await send(family,'/v1/links',null,child.device);assert.equal(status.status,200);
  assert.equal(status.body.links[0].link_id,child.linkId);
  const c=await send(auth,'/v1/auth/account-delete/challenge',{},parent);
  assert.equal(c.status,200);
  const deleted=await send(auth,'/v1/auth/account-delete',{idToken:nonceAssertion('trial-expired',c.body.nonce),confirm:true},parent);
  assert.deepEqual(deleted,{status:200,body:{deleted:true}});
  assert.equal((await db.query('select 1 from family_private.qa_pro_trials where parent_uid=$1',[actor.uid])).rows.length,0);
  assert.equal(await trial(parent,true),null);
  assert.deepEqual(await send(family,'/v1/links',null,child.device),{status:200,body:{links:[],releaseOnly:true}});
  const fresh=await login('trial-expired');assert.equal((await trial(fresh,true)).trialUsed,false);
  await db.exec('reset role; set role authenticated');
  try {await assert.rejects(()=>db.query('select * from family_private.qa_pro_trials'))}
  finally {await db.exec('reset role; set role family_backend')}
});
