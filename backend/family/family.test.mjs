import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID, randomBytes, createHash } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { PGlite } from '@electric-sql/pglite';

let db;
const digest = () => createHash('sha256').update(randomBytes(24)).digest();
const roleNames = new Set(['service_role','family_backend','authenticated','anon']);
const val = async (sql, args = []) => (await db.query(sql, args)).rows[0]?.result;
const uuid = () => randomUUID();

async function as(role, uid, callback) {
  assert.ok(roleNames.has(role));
  await db.exec('set role ' + role);
  try {
    await db.query("select set_config('request.jwt.claim.sub', $1, false)", [uid ?? '']);
    return await callback();
  } finally {
    await db.exec('reset role');
    await db.query("select set_config('request.jwt.claim.sub', '', false)");
  }
}
const service = (args, fn) => as('family_backend', args, fn);
async function fixture() {
  const parent = uuid(), device = uuid(), other = uuid();
  await service(null, async () => {
    assert.equal(await val('select family_private.register_actor($1,$2,$3,$4) as result',[parent,'parent','family-alpha-v1',true]),true);
    assert.equal(await val('select family_private.register_actor($1,$2,$3,$4) as result',[other,'parent','family-alpha-v1',true]),true);
    assert.equal(await val('select family_private.register_actor($1,$2,$3,$4) as result',[device,'device','family-alpha-v1',true]),true);
  });
  return { parent, device, other, token: digest() };
}
async function issue(f) {
  return service(null, () => val('select family_private.issue_invite($1,$2) as result', [f.parent, f.token]));
}
async function claim(f, invite, consent = true, token = f.token, actor = f.device) {
  return service(null, () => val('select family_private.claim_invite($1,$2,$3,$4) as result', [invite, actor, token, consent]));
}
async function approve(f, invite, actor = f.parent) {
  return service(null, () => val('select family_private.approve_invite($1,$2) as result', [invite, actor]));
}
async function pair(f) {
  const invite = await issue(f);
  assert.ok(invite);
  assert.equal(await claim(f, invite), true);
  const link = await approve(f, invite);
  assert.ok(link);
  return { invite, link };
}
async function publish(link, actor, expected = 0, limit = 120, enabled = true, mask = 127, start = 1320, end = 420, paused = false) {
  return service(null, () => val('select family_private.publish_policy($1,$2,$3,$4,$5,$6,$7,$8,$9) as result',
    [link,actor,expected,limit,enabled,mask,start,end,paused]));
}
async function report(link, actor, revision, seq, used = 30, status = 'counting') {
  return service(null, () => val('select family_private.report_status($1,$2,$3,$4,$5,$6) as result',
    [link,actor,revision,seq,used,status]));
}
async function canRead(table, link, uid) {
  assert.ok(['family_links','family_policies','family_device_status'].includes(table));
  const column = table === 'family_links' ? 'id' : 'link_id';
  return as('authenticated', uid, async () => (await db.query('select * from public.'+table+' where '+column+' = $1', [link])).rows);
}

before(async () => {
  db = new PGlite();
  // Local stand-in for Supabase's pre-existing roles and auth.uid(); do not deploy.
  await db.exec(`
    create role anon nologin;
    create role authenticated nologin;
    create role service_role nologin bypassrls;
    create role family_backend nologin nobypassrls;
    create table public.unrelated_application_secret(value text);
    insert into public.unrelated_application_secret values ('dummy only');
    revoke all on public.unrelated_application_secret from public;
    create schema auth;
    create function auth.uid() returns uuid language sql stable as
      $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
    grant usage on schema auth to anon,authenticated,service_role,family_backend;
    grant execute on function auth.uid() to anon,authenticated,service_role,family_backend;
  `);
  for (const file of ['schema.prototype.sql','schema.bonus.sql','schema.pair-code.sql']) await db.exec(await readFile(new URL(file, import.meta.url), 'utf8'));
});
after(async () => { if (db) await db.close(); });

test('direct client cannot issue tickets or read their digests', async () => {
  const f = await fixture(); const invite = await issue(f);
  assert.ok(invite);
  await as('authenticated', f.parent, async () => {
    await assert.rejects(() => db.query('select * from family_private.invites'));
    await assert.rejects(() => db.query('select family_private.issue_invite($1,$2)', [f.parent,f.token]));
  });
});
test('unregistered identity cannot issue or claim', async () => {
  const f = await fixture();
  const denied = await service(null, () => val('select family_private.issue_invite($1,$2) as result',[uuid(),f.token]));
  assert.equal(denied, null);
  assert.equal(await claim(f, await issue(f), true, f.token, uuid()), false);
});
test('wrong secret or no consent cannot claim', async () => {
  const f=await fixture(); const i=await issue(f);
  assert.equal(await claim(f,i,false),false);
  assert.equal(await claim(f,i,true,digest()),false);
  assert.equal(await claim(f,i),true);
});
test('expired invite cannot be claimed or approved', async () => {
  const f=await fixture(); const i=await issue(f);
  await db.query("update family_private.invites set issued_at=clock_timestamp()-interval '6 minutes',expires_at=clock_timestamp()-interval '1 minute' where id=$1",[i]);
  assert.equal(await claim(f,i),false);
  const f2=await fixture(); const i2=await issue(f2); assert.equal(await claim(f2,i2),true);
  await db.query("update family_private.invites set issued_at=clock_timestamp()-interval '6 minutes',expires_at=clock_timestamp()-interval '1 minute' where id=$1",[i2]);
  assert.equal(await approve(f2,i2),null);
});
test('only parent who issued can approve a claimed invite; replay rejected', async () => {
  const f=await fixture(); const i=await issue(f);
  assert.equal(await approve(f,i),null);
  assert.equal(await claim(f,i),true);
  assert.equal(await claim(f,i),false);
  assert.equal(await approve(f,i,f.other),null);
  assert.ok(await approve(f,i));
  assert.equal(await approve(f,i),null);
});
test('a device cannot silently be reassigned to a different family', async () => {
  const f=await fixture(); await pair(f);
  const second={parent:f.other,device:f.device,token:digest()};
  const i=await issue(second); assert.equal(await claim(second,i),true);
  assert.equal(await approve(second,i),null);
});
test('device can decline invite; revoked invitation cannot be approved', async () => {
  const f=await fixture(); const i=await issue(f); assert.equal(await claim(f,i),true);
  const denied=await service(null,()=>val('select family_private.revoke_invite($1,$2) as result',[i,f.other]));
  assert.equal(denied,false);
  const revoked=await service(null,()=>val('select family_private.revoke_invite($1,$2) as result',[i,f.device]));
  assert.equal(revoked,true); assert.equal(await approve(f,i),null);
});
test('RLS hides links from strangers and unauthenticated visitors', async () => {
  const f=await fixture(); const {link}=await pair(f);
  assert.equal((await canRead('family_links',link,f.parent)).length,1);
  assert.equal((await canRead('family_links',link,f.device)).length,1);
  assert.equal((await canRead('family_links',link,f.other)).length,0);
  await as('anon', null, async()=>assert.rejects(()=>db.query('select * from public.family_links')));
});
test('only verified linked parent publishes, and stale expected revision is rejected', async () => {
  const f=await fixture(); const {link}=await pair(f);
  assert.equal(await publish(link,f.other),null);
  assert.equal(await publish(link,f.device),null);
  assert.equal(await publish(link,f.parent,0,0),null);
  assert.equal(await publish(link,f.parent,0,120,true,0),null);
  assert.equal(await publish(link,f.parent,0,120,true,127,420,420),null);
  assert.equal(Number(await publish(link,f.parent)),1);
  assert.equal(await publish(link,f.parent,0),null);
  assert.equal(Number(await publish(link,f.parent,1,90)),2);
});
test('clients cannot directly write policies or read another family', async () => {
  const f=await fixture(); const {link}=await pair(f); await publish(link,f.parent);
  assert.equal((await canRead('family_policies',link,f.parent)).length,1);
  assert.equal((await canRead('family_policies',link,f.device)).length,1);
  assert.equal((await canRead('family_policies',link,f.other)).length,0);
  await as('authenticated', f.parent, async () => {
    await assert.rejects(()=>db.query('update public.family_policies set limit_minutes=1440 where link_id=$1',[link]));
    await assert.rejects(()=>db.query('update public.family_links set device_uid=$1 where id=$2',[f.other,link]));
  });
});
test('reports require correct device, published revision and monotonic sequence', async () => {
  const f=await fixture(); const {link}=await pair(f); await publish(link,f.parent);
  assert.equal(await report(link,f.other,1,1),false);
  assert.equal(await report(link,f.parent,1,1),false);
  assert.equal(await report(link,f.device,2,1),false);
  assert.equal(await report(link,f.device,1,1,30),true);
  assert.equal(await report(link,f.device,1,1,400),false);
  assert.equal(await report(link,f.device,1,2,45),true);
  assert.equal((await canRead('family_device_status',link,f.parent))[0].used_seconds,45);
  assert.equal((await canRead('family_device_status',link,f.other)).length,0);
});
test('revocation hides data and blocks later commands/reports', async () => {
  const f=await fixture(); const {link}=await pair(f); await publish(link,f.parent); await report(link,f.device,1,1);
  const denied=await service(null,()=>val('select family_private.revoke_link($1,$2) as result',[link,f.other]));
  assert.equal(denied,false);
  const revoked=await service(null,()=>val('select family_private.revoke_link($1,$2) as result',[link,f.device]));
  assert.equal(revoked,true);
  assert.equal(await publish(link,f.parent,1),null);
  assert.equal(await report(link,f.device,1,2),false);
  assert.equal((await canRead('family_links',link,f.parent)).length,0);
  assert.equal((await canRead('family_device_status',link,f.device)).length,0);
});
test('invite creation has a persisted per-parent budget', async () => {
  const f=await fixture();
  for(let i=0;i<5;i++) assert.ok(await issue({...f,token:digest()}));
  assert.equal(await issue({...f,token:digest()}),null);
  await db.query("update family_private.parents set issue_window=clock_timestamp()-interval '6 minutes' where uid=$1",[f.parent]);
  assert.ok(await issue({...f,token:digest()}));
});
test('failed claims exhaust device budget; cooldown resets it', async () => {
  const f=await fixture();const i=await issue(f);
  for(let j=0;j<10;j++) assert.equal(await claim(f,i,true,digest()),false);
  assert.equal(await claim(f,i),false);
  await db.query("update family_private.devices set claim_window=clock_timestamp()-interval '6 minutes' where uid=$1",[f.device]);
  assert.equal(await claim(f,i),true);
});

// Authenticate through an injected, deterministic test-only session map.
import { createFamilyHandler, createFamilyCommands, createSupabaseAuthenticator } from './family-api.mjs';
const apiPolicy = linkId => ({linkId,expectedRevision:'0',limitMinutes:120,scheduleEnabled:true,
  dayMask:127,startMinute:1320,endMinute:420,manualPause:false});
function apiFor(f,labCodeKey) {
  const tokens = new Map([
    ['parent-session',{ uid:f.parent,kind:'parent' }],
    ['device-session',{ uid:f.device,kind:'device' }],
    ['stranger-session',{ uid:f.other,kind:'parent' }],
  ]);
  const commands=createFamilyCommands((sql,params)=>service(null,()=>db.query(sql,params)));
  return createFamilyHandler({authenticate:async token=>tokens.get(token)??null,commands,labCodeKey});
}
async function call(api,path,token,body,method='POST') {
  const headers={};
  if(token) headers.Authorization='Bearer '+token;
  if(method==='POST') headers['Content-Type']='application/json';
  const response=await api(new Request('https://local-contract.invalid'+path,
    {method,headers,...(method==='POST'?{body:JSON.stringify(body)}:{})}));
  return {status:response.status,body:await response.json(),cache:response.headers.get('Cache-Control')};
}
async function linkViaApi(api) {
  const created=await call(api,'/v1/pairing/invite','parent-session',{});
  assert.equal(created.status,201);
  const claimed=await call(api,'/v1/pairing/claim','device-session',
    {inviteId:created.body.inviteId,token:created.body.token,consent:true});
  assert.equal(claimed.status,200);
  const approved=await call(api,'/v1/pairing/approve','parent-session',{inviteId:created.body.inviteId});
  assert.equal(approved.status,200);
  return approved.body.linkId;
}
test('HTTP authentication fails closed and does not trust actor IDs in JSON',async()=>{
  const f=await fixture(),api=apiFor(f);
  assert.equal((await call(api,'/v1/pairing/invite',null,{})).status,401);
  assert.equal((await call(api,'/v1/pairing/invite','invalid',{})).status,401);
  assert.equal((await call(api,'/v1/pairing/invite','device-session',{})).status,403);
  assert.equal((await call(api,'/v1/pairing/invite','stranger-session',{parentUid:f.parent})).status,400);
});
test('HTTP flow requires consent and parent approval; token not returned after claim',async()=>{
  const f=await fixture(),api=apiFor(f);
  const invitation=await call(api,'/v1/pairing/invite','parent-session',{});
  assert.equal(invitation.status,201);
  assert.equal(invitation.cache,'no-store');
  assert.ok(/^[A-Za-z0-9_-]{32}$/.test(invitation.body.token));
  const input={inviteId:invitation.body.inviteId,token:invitation.body.token,consent:false};
  assert.equal((await call(api,'/v1/pairing/claim','device-session',input)).status,400);
  assert.equal((await call(api,'/v1/pairing/approve','parent-session',{inviteId:input.inviteId})).status,409);
  const claimed=await call(api,'/v1/pairing/claim','device-session',{...input,consent:true});
  assert.equal(claimed.status,200);assert.equal(claimed.body.pendingParentApproval,true);
  assert.equal(claimed.body.token,undefined);
  assert.equal((await call(api,'/v1/pairing/approve','stranger-session',{inviteId:input.inviteId})).status,409);
  assert.equal((await call(api,'/v1/pairing/approve','parent-session',{inviteId:input.inviteId})).status,200);
  assert.equal((await call(api,'/v1/pairing/approve','parent-session',{inviteId:input.inviteId})).status,409);
});
test('HTTP revision pending until device report, no cross-family read or write',async()=>{
  const f=await fixture(),api=apiFor(f),linkId=await linkViaApi(api);
  const p=apiPolicy(linkId);
  assert.equal((await call(api,'/v1/policy','stranger-session',p)).status,409);
  assert.equal((await call(api,'/v1/policy','device-session',p)).status,403);
  const publish=await call(api,'/v1/policy','parent-session',p);
  assert.equal(publish.body.status,'pending_device_confirmation');assert.equal(publish.body.revision,'1');
  assert.equal((await call(api,'/v1/policy','parent-session',p)).status,409);
  const stranger=await call(api,'/v1/links','stranger-session',null,'GET');
  assert.equal(stranger.body.links.length,0);
  const pending=await call(api,'/v1/links','parent-session',null,'GET');
  assert.equal(pending.body.links[0].applied_revision,null);
  const input={linkId,appliedRevision:'1',reportSeq:'1',usedSeconds:60,status:'blocked'};
  assert.equal((await call(api,'/v1/report','parent-session',input)).status,403);
  assert.equal((await call(api,'/v1/report','device-session',input)).status,200);
  assert.equal((await call(api,'/v1/report','device-session',input)).status,409);
  const confirmed=await call(api,'/v1/links','parent-session',null,'GET');
  assert.equal(confirmed.body.links[0].applied_revision,'1');
  assert.equal(confirmed.body.links[0].status,'blocked');
});
test('HTTP revocation blocks further writes and hides link',async()=>{
  const f=await fixture(),api=apiFor(f),linkId=await linkViaApi(api);
  assert.equal((await call(api,'/v1/links/revoke','stranger-session',{linkId})).status,404);
  assert.equal((await call(api,'/v1/links/revoke','device-session',{linkId})).status,200);
  assert.equal((await call(api,'/v1/policy','parent-session',apiPolicy(linkId))).status,409);
  assert.equal((await call(api,'/v1/links','parent-session',null,'GET')).body.links.length,0);
});
test('HTTP validates body size, content type and numeric revision precision',async()=>{
  const f=await fixture(),api=apiFor(f);
  const oversized=await api(new Request('https://local-contract.invalid/v1/pairing/invite',{
    method:'POST',headers:{Authorization:'Bearer parent-session','Content-Type':'application/json'},body:' '.repeat(9000)}));
  assert.equal(oversized.status,413);
  const wrong=await api(new Request('https://local-contract.invalid/v1/pairing/invite',{
    method:'POST',headers:{Authorization:'Bearer parent-session','Content-Type':'text/plain'},body:'{}'}));
  assert.equal(wrong.status,415);
  assert.equal((await call(api,'/v1/policy','parent-session',{...apiPolicy(uuid()),expectedRevision:'9223372036854775808'})).status,400);
});
test('Supabase auth adapter trusts verified server identity, not editable metadata',async()=>{
  const f=await fixture();let passed;
  const auth=createSupabaseAuthenticator({url:'https://example.supabase.co',publishableKey:'sb_publishable_test',
    fetchImpl:async (url, options)=>{
      passed={url:String(url),header:options.headers.Authorization};
      return Response.json({id:f.device,is_anonymous:true,user_metadata:{role:'parent'},email_confirmed_at:'2026-12-01'});
    }});
  assert.deepEqual(await auth('session-token'),{uid:f.device,kind:'device'});
  assert.equal(passed.url,'https://example.supabase.co/auth/v1/user');
  assert.equal(passed.header,'Bearer session-token');
  const denied=createSupabaseAuthenticator({url:'https://example.supabase.co',publishableKey:'sb_publishable_test',
    fetchImpl:async()=>new Response(null,{status:401})});
  assert.equal(await denied('expired'),null);
  assert.throws(()=>createSupabaseAuthenticator({url:'https://example.supabase.co',publishableKey:'sb_secret_test'}));
});

test('registration requires explicit consent and cannot convert an anonymous device to parent', async()=>{
  const uid=uuid();
  const register=(kind,consent,notice='family-alpha-v1')=>service(null,()=>val(
    'select family_private.register_actor($1,$2,$3,$4) as result',[uid,kind,notice,consent]));
  assert.equal(await register('device',false),false);
  assert.equal(await register('device',true,'wrong-version'),false);
  assert.equal(await register('device',true),true);
  assert.equal(await register('device',true),true);
  assert.equal(await register('parent',true),false);
  assert.equal(await service(null,()=>val('select family_private.issue_invite($1,$2) as result',[uid,digest()])),null);
});
test('HTTP registration uses verified session role and prompts consent',async()=>{
  const f={parent:uuid(),device:uuid(),other:uuid()};const api=apiFor(f);
  assert.equal((await call(api,'/v1/pairing/invite','parent-session',{})).status,409);
  assert.equal((await call(api,'/v1/register','parent-session',{consent:false,noticeVersion:'family-alpha-v1'})).status,400);
  assert.equal((await call(api,'/v1/register','device-session',{consent:true,noticeVersion:'family-alpha-v1',role:'parent'})).status,400);
  assert.deepEqual((await call(api,'/v1/register','parent-session',{consent:true,noticeVersion:'family-alpha-v1'})).body,{registered:true,role:'parent'});
  assert.deepEqual((await call(api,'/v1/register','device-session',{consent:true,noticeVersion:'family-alpha-v1'})).body,{registered:true,role:'device'});
  assert.ok(await linkViaApi(api));
});

test('least-privilege backend has no BYPASSRLS and cannot read unrelated tables',async()=>{
  const row=(await db.query("select rolbypassrls from pg_roles where rolname='family_backend'")).rows[0];
  assert.equal(row.rolbypassrls,false);
  await service(null,async()=>assert.rejects(()=>db.query('select * from public.unrelated_application_secret')));
});
import { FamilyClient, confirmationState } from './family-client.mjs';
test('future browser client uses real API and never invents a confirmation',async()=>{
  const f={parent:uuid(),device:uuid(),other:uuid()};const api=apiFor(f);
  const fetchImpl=(url,options)=>api(new Request(url,options));
  const parentClient=new FamilyClient({apiOrigin:'https://local-contract.invalid',getAccessToken:async()=>'parent-session',fetchImpl});
  const deviceClient=new FamilyClient({apiOrigin:'https://local-contract.invalid',getAccessToken:async()=>'device-session',fetchImpl});
  await parentClient.register('family-alpha-v1',true);await deviceClient.register('family-alpha-v1',true);
  const invite=await parentClient.issueInvite();await deviceClient.claimInvite(invite.inviteId,invite.token,true);
  const {linkId}=await parentClient.approveInvite(invite.inviteId);
  assert.equal(confirmationState((await parentClient.links())[0]).label,'not_configured');
  await parentClient.publishPolicy(apiPolicy(linkId));
  assert.equal(confirmationState((await parentClient.links())[0]).label,'waiting_confirmation');
  await deviceClient.reportStatus({linkId,appliedRevision:'1',reportSeq:'1',usedSeconds:60,status:'blocked'});
  const reported=(await parentClient.links())[0];
  const status=confirmationState(reported,Date.parse(reported.reported_at)+5000);
  assert.deepEqual(status,{label:'device_confirmed',status:'blocked'});
  assert.deepEqual(confirmationState(reported,Date.parse(reported.reported_at)+120001),{label:'stale',status:null});
  await deviceClient.revokeLink(linkId);assert.deepEqual(await parentClient.links(),[]);
});
test('future client requires HTTPS, will not leak bearer via redirect or silently simulate',async()=>{
  assert.throws(()=>new FamilyClient({apiOrigin:'http://insecure.invalid',getAccessToken:()=> 'x'}));
  let options;
  const client=new FamilyClient({apiOrigin:'https://local-contract.invalid',getAccessToken:()=> 'local-fixture',
    fetchImpl:async(url,o)=>{options=o;throw new Error('network down');}});
  await assert.rejects(()=>client.links(),error=>error.code==='connection_unavailable');
  assert.equal(options.redirect,'error');assert.equal(options.credentials,'omit');assert.equal(options.cache,'no-store');
});

test('three children and four devices are grouped under one parent with separate budgets', async()=>{
  const f=await fixture(),api=apiFor(f);
  const children=[];
  for(const displayName of ['Ana','Lucas','Sofia']){
    const out=await call(api,'/v1/children/create','parent-session',{displayName});
    assert.equal(out.status,201); children.push(out.body.childId);
  }
  assert.equal(new Set(children).size,3);
  const links=[];
  for(let i=0;i<4;i++){
    const device=i===0?f.device:uuid();
    if(i>0)await service(null,()=>val('select family_private.register_actor($1,$2,$3,$4) as result',[device,'device','family-alpha-v1',true]));
    const {link}=await pair({...f,device,token:digest()});
    const childId=children[i===3?1:i];
    assert.equal((await call(api,'/v1/children/assign','parent-session',{childId,linkId:link})).status,200);
    assert.equal(Number(await publish(link,f.parent,0,60+30*i)),1);
    assert.equal(await report(link,device,1,1,60+i*60,'counting'),true);
    links.push({link,device,childId});
  }
  const group=await call(api,'/v1/children','parent-session',null,'GET');
  assert.equal(group.status,200);
  assert.deepEqual(group.body.children.map(c=>c.display_name).sort(),['Ana','Lucas','Sofia']);
  assert.deepEqual(group.body.children.map(c=>c.linked_devices).sort(),[1,1,2]);
  const listed=await call(api,'/v1/links','parent-session',null,'GET');
  assert.deepEqual(listed.body.links.map(l=>l.limit_minutes).sort((a,b)=>a-b),[60,90,120,150]);
  assert.equal(listed.body.links.every(l=>links.some(x=>x.link===l.link_id&&x.childId===l.child_id)),true);
  assert.equal((await call(api,'/v1/children','stranger-session',null,'GET')).body.children.length,0);
  assert.equal((await call(api,'/v1/children','device-session',null,'GET')).status,403);
  const childView=await call(api,'/v1/links','device-session',null,'GET');
  assert.equal(childView.body.links.length,1);
  assert.equal(childView.body.links[0].child_id,null);
  await service(null,()=>val('select family_private.revoke_link($1,$2) as result',[links[3].link,f.parent]));
  const updated=await call(api,'/v1/children','parent-session',null,'GET');
  assert.deepEqual(updated.body.children.map(c=>c.linked_devices).sort(),[1,1,1]);
});

test('profile creation, relabel and assignment are parent-scoped and cannot expose siblings',async()=>{
  const f=await fixture(),api=apiFor(f);
  const child=(await call(api,'/v1/children/create','parent-session',{displayName:'Perfil A'})).body.childId;
  const other=(await call(api,'/v1/children/create','stranger-session',{displayName:'Outro'})).body.childId;
  const link=await linkViaApi(api);
  assert.equal((await call(api,'/v1/children/create','device-session',{displayName:'X'})).status,403);
  assert.equal((await call(api,'/v1/children/create','parent-session',{displayName:'  '})).status,400);
  assert.equal((await call(api,'/v1/children/create','parent-session',{displayName:'A',parentUid:f.other})).status,400);
  assert.equal((await call(api,'/v1/children/assign','parent-session',{childId:other,linkId:link})).status,404);
  assert.equal((await call(api,'/v1/children/assign','stranger-session',{childId:other,linkId:link})).status,404);
  assert.equal((await call(api,'/v1/children/assign','device-session',{childId:child,linkId:link})).status,403);
  assert.equal((await call(api,'/v1/children/assign','parent-session',{childId:child,linkId:link})).status,200);
  assert.equal((await call(api,'/v1/children/rename','stranger-session',{childId:child,displayName:'Não permitido'})).status,404);
  assert.equal((await call(api,'/v1/children/rename','parent-session',{childId:child,displayName:'Perfil B'})).status,200);
  assert.equal((await call(api,'/v1/children','parent-session',null,'GET')).body.children[0].display_name,'Perfil B');
  await as('authenticated',f.parent,async()=>{
    await assert.rejects(()=>db.query('select * from family_private.child_profiles'));
    await assert.rejects(()=>db.query('update public.family_links set child_id=$1 where id=$2',[other,link]));
  });
  await service(null,async()=>{
    await assert.rejects(()=>db.query('update public.family_links set child_id=$1 where id=$2',[other,link]));
  });
});

test('family client groups children and distinguishes a confirmed block from stale or unlinked devices',async()=>{
  const f=await fixture(),api=apiFor(f);
  const client=new FamilyClient({apiOrigin:'https://local-contract.invalid',getAccessToken:async()=>'parent-session',
    fetchImpl:(url,options)=>api(new Request(url,options))});
  const {childId}=await client.createChild('Perfil novo');
  await client.renameChild(childId,'Perfil atualizado');
  const linkId=await linkViaApi(api);
  await client.assignChild(childId,linkId);
  const profiles=await client.children();
  assert.equal(profiles[0].display_name,'Perfil atualizado');
  const links=await client.links();
  const {familyOverview}=await import('./family-client.mjs');
  assert.equal(familyOverview(profiles,links).profiles[0].pendingOrUnknown,1);
  await client.publishPolicy(apiPolicy(linkId));
  await report(linkId,f.device,1,1,60,'blocked');
  const reported=await client.links();
  const fresh=familyOverview(profiles,reported,Date.parse(reported[0].reported_at)+1000);
  assert.equal(fresh.profiles[0].confirmedBlocked,1);
  const stale=familyOverview(profiles,reported,Date.parse(reported[0].reported_at)+130000);
  assert.equal(stale.profiles[0].confirmedBlocked,0);
  assert.equal(stale.profiles[0].pendingOrUnknown,1);
});

test('bonus requires owner, current device clock and acknowledged revision; retry is idempotent',async()=>{
  const f=await fixture(),api=apiFor(f),linkId=await linkViaApi(api);
  const zone='America/Sao_Paulo',day=new Intl.DateTimeFormat('sv-SE',{timeZone:zone}).format(new Date());
  const grant={linkId,expectedRevision:'1',requestId:uuid(),day,minutes:30};
  const post=(body=grant,actor='parent-session')=>call(api,'/v1/bonus',actor,body);
  const status={linkId,appliedRevision:'1',reportSeq:'1',usedSeconds:7200,status:'blocked',zone,day,extraMinutes:0};
  const clock=body=>call(api,'/v1/report-clock','device-session',body);
  assert.equal((await call(api,'/v1/policy','parent-session',{...apiPolicy(linkId),manualPause:true})).status,200);
  assert.equal((await post()).status,409);
  assert.equal((await clock({...status,day:'2020-01-01'})).status,409);
  assert.equal((await clock(status)).status,200);
  assert.equal((await post(grant,'device-session')).status,403);
  assert.equal((await post(grant,'stranger-session')).status,409);
  assert.equal((await post({...grant,minutes:45})).status,400);
  assert.equal((await post({...grant,day:'2020-01-01'})).status,409);
  assert.equal((await post()).body.revision,'2');
  assert.equal((await post()).body.revision,'2');
  assert.equal((await post({...grant,minutes:60})).status,409);
  assert.equal((await post({...grant,requestId:uuid()})).status,409);
  const [row]=(await call(api,'/v1/links','device-session',null,'GET')).body.links;
  assert.equal(row.limit_minutes,120);
  assert.equal(row.bonus_minutes,30);
  assert.equal(row.bonus_date,day);
  assert.equal(row.grant_zone,zone);
  assert.equal(row.manual_pause,true);
  assert.equal(row.schedule_enabled,true);
  assert.equal(row.eligible_day,null);
  assert.equal(new Date(row.bonus_until).getTime(),Date.parse(day+'T03:00:00Z')+86400000);
  const updated={...status,appliedRevision:'2',reportSeq:'2'};
  assert.equal((await clock(updated)).status,409);
  assert.equal((await clock({...updated,extraMinutes:30})).status,200);
  assert.equal((await post({...grant,requestId:uuid(),expectedRevision:'2',minutes:15})).body.revision,'3');
  await as('authenticated',f.parent,()=>assert.rejects(()=>db.query('select * from family_private.daily_grants')));
  await call(api,'/v1/links/revoke','parent-session',{linkId});
  assert.equal((await post()).status,409);
});

test('Short pairing requires consent, single use and adult confirmation, or fails closed',async()=>{
  for(const mode of ['valid','expired','budget']){
    const f=await fixture(),api=apiFor(f,randomBytes(32));
    const {body:{code,inviteId}}=await call(api,'/v1/pairing/invite','parent-session',{});
    assert.ok(/^[0-9]{6}$/.test(code));
    const claim=(value=code,consent=true)=>call(api,'/v1/pairing/claim-code','device-session',{code:value,consent});
    assert.ok((await claim(code,false)).status>=400);
    if(mode==='expired')await db.query("update family_private.invites set issued_at=now()-interval '6 minutes',expires_at=now()-interval '1 minute' where id=$1",[inviteId]);
    if(mode==='budget')for(let n=0;n<10;n++)await claim(code==='000000'?'000001':'000000');
    const res=await claim();
    if(mode==='valid'){
      assert.equal(res.body.pendingParentApproval,true);
      assert.equal((await claim()).status,409);
      assert.equal((await call(api,'/v1/pairing/approve','parent-session',{inviteId})).status,200);
    }else assert.equal(res.status,409);
  }
});

test('Short pairing rolling budget survives API recreation, rejects the 31st claim, and expires without crossing families',async()=>{
  await db.exec("update family_private.short_code_budget set attempts='{}' where singleton");
  const key=randomBytes(32);
  const families=[];
  for(let i=0;i<4;i++)families.push(await fixture());
  const owner=families[3];
  const {body:{code,inviteId}}=await call(apiFor(owner,key),'/v1/pairing/invite','parent-session',{});
  assert.ok(/^[0-9]{6}$/.test(code));
  const wrong=code==='000000'?'000001':'000000';
  // Three separate device identities and freshly constructed handlers for
  // each call simulate multiple API instances or restarts, using one DB.
  for(const f of families.slice(0,3)){
    for(let i=0;i<10;i++){
      const result=await call(apiFor(f,key),'/v1/pairing/claim-code','device-session',{code:wrong,consent:true});
      assert.equal(result.status,409);
    }
  }
  const attempt=()=>call(apiFor(owner,key),'/v1/pairing/claim-code','device-session',{code,consent:true});
  assert.equal((await attempt()).status,429);
  assert.equal(await val('select cardinality(attempts) as result from family_private.short_code_budget'),30);
  // Neither exhausted budget nor a successful DB claim impersonates adult approval.
  assert.equal((await call(apiFor(owner,key),'/v1/pairing/approve','parent-session',{inviteId})).status,409);
  await as('authenticated',owner.parent,async()=>{
    await assert.rejects(()=>db.query('select * from family_private.short_code_budget'));
    await assert.rejects(()=>db.query("update family_private.short_code_budget set attempts='{}'"));
  });
  // Age entries in a disposable fixture. Keep one still within the rolling window.
  await db.exec("update family_private.short_code_budget set attempts=array_append(array_fill(now()-interval '6 minutes',array[29]),now()-interval '4 minutes') where singleton");
  assert.equal((await attempt()).status,200);
  assert.equal(await val('select cardinality(attempts) as result from family_private.short_code_budget'),2);
  assert.equal((await call(apiFor(owner,key),'/v1/pairing/approve','stranger-session',{inviteId})).status,409);
  assert.equal((await call(apiFor(owner,key),'/v1/pairing/approve','parent-session',{inviteId})).status,200);
  assert.equal((await attempt()).status,409);
  // Missing shared budget cannot silently open the local rate limiter.
  await db.exec('delete from family_private.short_code_budget where singleton');
  try { assert.equal((await attempt()).status,503); }
  finally { await db.exec('insert into family_private.short_code_budget(singleton) values(true)'); }
});
