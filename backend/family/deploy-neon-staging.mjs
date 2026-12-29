// Single-use deployment in the isolated authorized test project. No owner keys,
// bearer tokens, request bodies, or SQL parameters are printed or uploaded.
import {execFile} from 'node:child_process';
import {promisify} from 'node:util';
import {randomBytes} from 'node:crypto';
import pg from 'pg';
import {bootstrapStagingDatabase,validateStagingDbUrl,stagingHealth} from './staging-db.mjs';
import {createScopedQuery} from './transport.mjs';
import {createStagingIdentities} from './staging-auth.mjs';
import {NEON_BRANCH_ID,UNUSED_NEON_VARIABLES,DISABLED} from './staging-neon.mjs';
const exec=promisify(execFile);
const projectId='weathered-breeze-94627983';
const projectName='wifilimit-staging-db';
const dbName='wifilimit_staging';
const slug='wifilimitstaging';
const prefix='/projects/'+projectId;
const branch=prefix+'/branches/'+NEON_BRANCH_ID;
const check=(ok,description)=>{if(!ok)throw new Error(description)};
let phase='scope';
const key=process.env.NEON_STAGING_API_KEY??'';
const bin=process.env.NEON_CLI_BIN;
async function api(path){
  const response=await fetch('https://console.neon.tech/api/v2'+path,{headers:{Authorization:'Bearer '+key},redirect:'error',signal:AbortSignal.timeout(20000)});
  if(!response.ok)throw Object.assign(new Error('Neon API refused '+phase),{safeStatus:response.status});
  return await response.json();
}
async function cli(args){
  const result=await exec(bin,[...args,'--project-id',projectId],{env:{...process.env,NEON_API_KEY:key,CI:'true',NO_COLOR:'1',DO_NOT_TRACK:'1'},
    timeout:180000,maxBuffer:2*1024*1024});
  return result.stdout;
}
async function smoke(base,fixture){
  const request=async(actor,path,body,origin)=>{
    const res=await fetch(base+path,{method:body===undefined?'GET':'POST',redirect:'error',signal:AbortSignal.timeout(20000),
      headers:{...(actor?{Authorization:'Bearer '+actor.token}:{}),...(body===undefined?{}:{'Content-Type':'application/json'}),...(origin?{Origin:origin}:{})},
      ...(body===undefined?{}:{body:JSON.stringify(body)})});
    return {status:res.status,body:await res.json()};
  };
  const expect=async(actor,path,body,status)=>{const result=await request(actor,path,body);check(result.status===status,'Hosted '+path+' status '+result.status+' expected '+status);return result.body};
  const h=await request(null,'/health');check(h.status===200&&h.body.ok===true,'Hosted health not ready');
  check((await request(null,'/v1/links')).status===401,'Unauthenticated access');
  check((await request(null,'/health',undefined,'https://example.invalid')).status===403,'Origin not rejected');
  const [parent,other,...devices]=fixture.clients;
  for(const actor of fixture.clients)await expect(actor,'/v1/register',{consent:true,noticeVersion:'family-alpha-v1'},200);
  const childIds=[];
  for(const displayName of ['Perfil fictício A','Perfil fictício B','Perfil fictício C']){
    const result=await expect(parent,'/v1/children/create',{displayName},201); childIds.push(result.childId);
  }
  const otherProfile=await expect(other,'/v1/children/create',{displayName:'Outra família fictícia'},201);
  const links=[];
  for(let i=0;i<devices.length;i++){
    const invite=await expect(parent,'/v1/pairing/invite',{},201);
    await expect(parent,'/v1/pairing/approve',{inviteId:invite.inviteId},409);
    await expect(devices[i],'/v1/pairing/claim',{inviteId:invite.inviteId,token:invite.token,consent:true},200);
    await expect(other,'/v1/pairing/approve',{inviteId:invite.inviteId},409);
    const approved=await expect(parent,'/v1/pairing/approve',{inviteId:invite.inviteId},200);links.push(approved.linkId);
    await expect(parent,'/v1/children/assign',{childId:childIds[Math.min(Math.max(i-1,0),2)],linkId:approved.linkId},200);
    await expect(parent,'/v1/children/assign',{childId:otherProfile.childId,linkId:approved.linkId},404);
    await expect(devices[i],'/v1/children',undefined,403);
    check((await expect(devices[i],'/v1/links',undefined,200)).links.length===1,'device isolation');
  }
  const p=await expect(parent,'/v1/links',undefined,200);
  const o=await expect(other,'/v1/links',undefined,200);
  check(p.links.length===4&&o.links.length===0,'family isolation');
  const children=await expect(parent,'/v1/children',undefined,200);
  check(children.children.map(x=>x.linked_devices).sort().join(',')==='1,1,2','profile counts');
  const rule={linkId:links[0],expectedRevision:'0',limitMinutes:120,scheduleEnabled:false,dayMask:127,startMinute:1320,endMinute:420,manualPause:true};
  const responses=await Promise.all([request(parent,'/v1/policy',rule),request(parent,'/v1/policy',rule)]);
  check(responses.map(r=>r.status).sort().join(',')==='200,409','revision concurrency');
  await expect(other,'/v1/policy',{...rule,expectedRevision:'1'},409);
  await expect(devices[0],'/v1/report',{linkId:links[0],appliedRevision:'1',reportSeq:'1',usedSeconds:60,status:'blocked'},200);
  const confirmed=(await expect(parent,'/v1/links',undefined,200)).links.find(l=>l.link_id===links[0]);
  check(confirmed?.revision==='1'&&confirmed.applied_revision==='1'&&confirmed.status==='blocked','device confirmation');
  for(const linkId of links)await expect(parent,'/v1/links/revoke',{linkId},200);
  for(const device of devices)check((await expect(device,'/v1/links',undefined,200)).links.length===0,'revocation');
  await expect(devices[0],'/v1/report',{linkId:links[0],appliedRevision:'1',reportSeq:'2',usedSeconds:60,status:'blocked'},409);
  console.log('HOSTED SMOKE PASSED: health, no-anonymous-access, origin denial, roles, two families, 3 profiles, 4 devices, consent, CAS, confirmation, revocation.');
}
async function main(){
  check(process.env.FAMILY_STAGING_DEPLOY_CONFIRM==='DEPLOY_ISOLATED_FREE_NEON_TEST_ONLY','explicit confirmation required');
  check(key.length>=40&&key.length<=180&&bin,'scoped secret and pinned CLI required');
  const {project}=await api(prefix);
  check(project?.id===projectId&&project?.name===projectName&&project?.region_id==='aws-us-east-1','wrong project or region');
  const {branch:dbBranch}=await api(branch);
  check(dbBranch?.id===NEON_BRANCH_ID&&dbBranch?.name==='main','wrong branch');
  const {databases}=await api(branch+'/databases');
  check(databases?.some(d=>d.name===dbName&&d.owner_name==='neondb_owner'),'dedicated database absent');
  const current=JSON.parse(await cli(['functions','list','--branch',NEON_BRANCH_ID,'--output','json']));
  check(Array.isArray(current)&&current.length===1&&current[0].slug===slug,'refusing unexpected hosted functions');
  const oldUrl=new URL(current[0].invocation_url);
  check(oldUrl.protocol==='https:'&&oldUrl.hostname.startsWith(NEON_BRANCH_ID+'-'+slug+'.')&&/\.aws\.neon\.tech$/i.test(oldUrl.hostname),'unexpected existing function URL');
  const health=await fetch(oldUrl.origin+'/health',{redirect:'error',signal:AbortSignal.timeout(15000)});
  check(health.status===503&&(await health.json()).ok===false,'refusing to repair a healthy or unexpected API');
  phase='database-provision';
  const raw=(await cli(['connection-string',NEON_BRANCH_ID,'--database-name',dbName,'--role-name','neondb_owner','--ssl','verify-full'])).trim();
  const admin=validateStagingDbUrl(raw);
  check(/\.aws\.neon\.tech$/i.test(admin.hostname)&&admin.username==='neondb_owner','unexpected owner connection');
  const password=randomBytes(32).toString('base64url');
  const runtime=new URL(admin);runtime.username='family_api';runtime.password=password;
  const runtimeUrl=runtime.toString();
  const adminDb=new pg.Client({connectionString:admin.toString(),ssl:{rejectUnauthorized:true},enableChannelBinding:true,connectionTimeoutMillis:15000});
  await adminDb.connect();
  try{
    // The previous hosted deployment is unhealthy and the existing database
    // already passed schema/role validation. Repair only if zero user records.
    const state=(await adminDb.query("select current_database() as db,(select count(*)::int from family_private.account_roles) as actors,(select count(*)::int from family_private.child_profiles) as children,(select count(*)::int from public.family_links) as links")).rows[0];
    check(state.db===dbName&&state.actors===0&&state.children===0&&state.links===0,'existing test data; refusing credential rotation');
    const role=(await adminDb.query("select rolcanlogin,rolinherit,rolsuper,rolbypassrls,rolcreatedb,rolcreaterole,pg_has_role('family_api','family_backend','member') as member from pg_roles where rolname='family_api'")).rows[0];
    check(role?.rolcanlogin&&!role.rolinherit&&!role.rolsuper&&!role.rolbypassrls&&!role.rolcreatedb&&!role.rolcreaterole&&role.member,'unexpected runtime role');
    await adminDb.query("alter role family_api password '"+password+"'");
  }finally{await adminDb.end();}
  console.log('Dedicated empty staging database reconciled; scoped runtime credential rotated.');
  phase='database-health';
  const pool=new pg.Pool({connectionString:runtimeUrl,ssl:{rejectUnauthorized:true},enableChannelBinding:true,max:2,connectionTimeoutMillis:15000});
  try{
    const scoped=createScopedQuery(pool);
    check(await stagingHealth(pool,scoped),'runtime DB role does not pass health');
    let denied=false;
    try{await pool.query('select * from family_private.account_roles')}catch{denied=true}
    check(denied,'runtime login has direct private-data privilege');
  }finally{await pool.end();}
  console.log('Restricted runtime role verified over TLS.');
  phase='function-deploy';
  const fixture=createStagingIdentities();
  const secrets={
    DATABASE_URL:runtimeUrl,DATABASE_URL_UNPOOLED:runtimeUrl,
    FAMILY_STAGING_ENABLED:'true',FAMILY_BEHIND_TLS_PROXY:'true',FAMILY_STAGING_DATABASE_URL:runtimeUrl,
    FAMILY_STAGING_ACTORS_JSON:JSON.stringify(fixture.actors),FAMILY_STAGING_END_AT:fixture.endsAt
  };
  for(const name of UNUSED_NEON_VARIABLES)secrets[name]=DISABLED;
  const args=['functions','deploy',slug,'--src','staging-neon.mjs','--branch',NEON_BRANCH_ID,'--wait'];
  for(const [name,value] of Object.entries(secrets))args.push('--env',name+'='+value);
  await cli(args);
  const deployed=JSON.parse(await cli(['functions','get',slug,'--branch',NEON_BRANCH_ID,'--output','json']));
  const url=new URL(deployed.invocation_url);
  check(deployed.active_deployment?.status==='completed'&&url.protocol==='https:'&&url.hostname.startsWith(NEON_BRANCH_ID+'-'+slug+'.')&&/\.aws\.neon\.tech$/i.test(url.hostname)&&!url.username&&!url.password&&!url.search,'invalid deployed endpoint');
  const base=url.origin;
  console.log('Staging API: '+base);
  console.log('Synthetic identities expire: '+fixture.endsAt);
  phase='hosted-smoke';
  await smoke(base,fixture);
}
main().catch(error=>{
  // Never emit Error objects with subprocess args, URLs or query values.
  const diagnostic=phase==='hosted-smoke'&&/^Hosted \/v1\/[a-z/]+ status \d+ expected \d+$/.test(error.message)?error.message:'';
  const pgCode=typeof error.code==='string'&&/^[0-9A-Z]{5}$/.test(error.code)?error.code:'';
  console.error('Staging deployment stopped safely at phase '+phase+(error.safeStatus?' (HTTP '+error.safeStatus+')':'')+(pgCode?' (DB '+pgCode+')':'')+(diagnostic?' '+diagnostic:''));
  process.exitCode=1;
});
