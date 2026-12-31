import {test,before,after} from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {createHash,randomUUID,randomBytes} from 'node:crypto';
import {PGlite} from '@electric-sql/pglite';
import {createCommercialAuthHandler,createCommercialAuthStore} from '../commercial-auth.mjs';
import {createCommercialFamilyHandler} from '../commercial-web.mjs';
import {createWebDeletionContract} from './web-deletion-contract.mjs';
const origin='https://privacy.fixture.invalid', known=new Map();
const hash=v=>createHash('sha256').update(v,'ascii').digest();
let db,auth,family,web,store,allowed=true;
const nonceAssertion=(sub,nonce)=>{const token='fixture-signed-'+randomUUID();known.set(token,{sub,nonce});return token;};
const verifyGoogle=async token=>known.get(token)??null;
const headers=(token=null,webOrigin=null)=>({'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{}),...(webOrigin?{Origin:webOrigin}:{})});
const send=async(handler,path,body=null,token=null,webOrigin=null)=>{
  const r=await handler(new Request(origin+path,{method:body===null?'GET':'POST',headers:headers(token,webOrigin),
    ...(body===null?{}:{body:JSON.stringify(body)})}));
  return {status:r.status,body:await r.json()};
};
const w=(path,body,customOrigin=origin)=>send(web,'/web/account-delete/'+path,body,null,customOrigin);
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
    '../schema.session-renewal.sql','../schema.account-deletion.sql','schema.web-deletion.qa.sql'])
    await db.exec(await readFile(new URL(name,import.meta.url),'utf8'));
  await db.exec('set role family_backend');
  const query=(sql,params)=>db.query(sql,params);store=createCommercialAuthStore(query);
  auth=createCommercialAuthHandler({store,verifyGoogle,allowAttempt:async()=>true});
  family=createCommercialFamilyHandler(query,store);
  web=createWebDeletionContract({query,verifyGoogle,allowAttempt:async()=>allowed,origin});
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
async function challenge(){
  const r=await w('challenge',{});assert.equal(r.status,200);assert.equal(r.body.expiresInSeconds,300);return r.body;
}
test('web deletion requires exact origin, trusted limiter, valid assertion and explicit confirmation',async()=>{
  assert.equal((await w('challenge',{},'https://other.invalid')).status,403);
  assert.equal((await w('challenge',{},null)).status,403);
  allowed=false;try{assert.equal((await w('challenge',{})).status,429)}finally{allowed=true}
  const c=await challenge(), idToken=nonceAssertion('nobody-fixture',c.nonce);
  assert.equal((await w('confirm',{idToken,proof:c.proof,confirm:false})).status,400);
  assert.equal((await w('confirm',{idToken:'invalid-signature',proof:c.proof,confirm:true})).status,401);
  assert.equal((await w('confirm',{idToken,proof:randomBytes(32).toString('base64url'),confirm:true})).status,401);
  const other=await challenge();
  assert.equal((await w('confirm',{idToken,proof:other.proof,confirm:true})).status,401);
  assert.equal((await w('confirm',{idToken,proof:c.proof,confirm:true})).body.state,'absent');
  // An account which never existed must not be created merely to delete it.
  assert.equal(Number((await db.query("select count(*) as n from family_private.google_parent_accounts where google_sub='nobody-fixture'")).rows[0].n),0);
  assert.equal((await w('confirm',{idToken,proof:c.proof,confirm:true})).status,401);
});
test('verified web deletion works when app is uninstalled and releases only own device',async()=>{
  const sub='own-web-delete-fixture', parent=await login(sub), second=await login(sub), other=await login('unrelated-web-fixture');
  const mine=await pair(parent), theirs=await pair(other);
  const adult=await store.authenticate(parent);
  const c=await challenge(),idToken=nonceAssertion(sub,c.nonce);
  const r=await w('confirm',{idToken,proof:c.proof,confirm:true});
  assert.deepEqual(r,{status:200,body:{state:'deleted'}});
  assert.deepEqual(await w('status',{nonce:c.nonce,proof:c.proof}),{status:200,body:{state:'deleted'}});
  assert.deepEqual(await w('confirm',{idToken,proof:c.proof,confirm:true}),r);
  assert.equal(await store.authenticate(parent),null);assert.equal(await store.authenticate(second),null);
  assert.equal(await store.authenticate(c.proof),null);
  assert.deepEqual(await send(family,'/v1/links',null,mine.device),{status:200,body:{links:[],releaseOnly:true}});
  assert.equal((await send(family,'/v1/children',null,mine.device)).status,401);
  assert.equal((await send(family,'/v1/links',null,theirs.device)).body.links[0].link_id,theirs.linkId);
  assert.ok(await store.authenticate(other));
  assert.equal((await db.query('select 1 from family_private.parents where uid=$1',[adult.uid])).rows.length,0);
  const fresh=await login(sub);assert.notEqual((await store.authenticate(fresh)).uid,adult.uid);
  assert.deepEqual(await w('confirm',{idToken,proof:c.proof,confirm:true}),r);
  assert.ok(await store.authenticate(fresh));
  assert.equal((await w('status',{nonce:c.nonce,proof:randomBytes(32).toString('base64url')})).body.state,'unknown');
  await db.exec('reset role; set role authenticated');
  try{await assert.rejects(()=>db.query('select * from family_private.qa_web_erase_challenges'))}
  finally{await db.exec('reset role; set role family_backend')}
});
test('expired web challenge and ordinary Google sign-in nonce cannot erase an account',async()=>{
  const sub='expiry-web-fixture',parent=await login(sub),c=await challenge();
  await db.exec('reset role');
  await db.query("update family_private.qa_web_erase_challenges set expires_at=clock_timestamp()-interval '1 second' where nonce_digest=$1",[hash(c.nonce)]);
  await db.exec('set role family_backend');
  assert.equal((await w('confirm',{idToken:nonceAssertion(sub,c.nonce),proof:c.proof,confirm:true})).status,401);
  const ordinary=await send(auth,'/v1/auth/google/challenge',{}),challenge2=await challenge();
  assert.equal((await w('confirm',{idToken:nonceAssertion(sub,ordinary.body.nonce),proof:challenge2.proof,confirm:true})).status,401);
  assert.ok(await store.authenticate(parent));
});
