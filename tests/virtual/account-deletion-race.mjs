// Disposable localhost PostgreSQL only. Run from backend/family with native bin argument.
import {execFileSync} from 'node:child_process';
import {writeFileSync,mkdtempSync,readFileSync,rmSync} from 'node:fs';
import {randomUUID,randomBytes} from 'node:crypto';
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
import {createServer} from 'node:net';
const {Client}=createRequire(process.cwd()+'/package.json')('pg');
const tmp=mkdtempSync('/tmp/wflab-delete-');
const password=randomBytes(32).toString('hex');
writeFileSync(tmp+'/password',password+'\n',{mode:0o600});
const run=(cmd,...args)=>execFileSync(process.argv[2]+'/'+cmd,args,{env:{PATH:'/usr/bin:/bin',LC_ALL:'C'},timeout:25000});
const reserve=createServer();
await new Promise((resolve,reject)=>reserve.once('error',reject).listen(0,'127.0.0.1',resolve));
const port=reserve.address().port;
await new Promise(resolve=>reserve.close(resolve));
const clients=Array.from({length:5},()=>new Client({host:'127.0.0.1',port,user:'lab',password,database:'postgres',ssl:false,connectionTimeoutMillis:2000,statement_timeout:10000}));
const value=async(c,sql,args)=>(await c.query('select family_private.'+sql+' as result',args)).rows[0]?.result;
const bytes=()=>randomBytes(32);
let started=false;
try{
  run('initdb','-D',tmp+'/db','--no-sync','-E','UTF8','-U','lab','--auth-local=reject','--auth-host=scram-sha-256','--pwfile='+tmp+'/password');
  run('pg_ctl','-D',tmp+'/db','-l',tmp+'/log','-o',"-c listen_addresses=127.0.0.1 -c unix_socket_directories='' -p "+port,'-w','start');
  started=true;
  await Promise.all(clients.map(c=>c.connect()));
  const [admin,a,b,c,d]=clients;
  console.log((await admin.query('show server_version')).rows);
  await admin.query("create role anon; create role authenticated; create role service_role bypassrls; create role family_backend; create schema auth; create function auth.uid() returns uuid language sql stable as 'select null::uuid'");
  for(const file of ['schema.prototype.sql','schema.bonus.sql','schema.commercial-auth.sql','qa/schema.account-deletion.qa.sql'])await admin.query(readFileSync(file,'utf8'));
  await Promise.all([a,b,c,d].map(s=>s.query('set role family_backend')));
  async function fixture(){
    const sub='fixture-'+randomUUID(),parent=randomUUID(),device=randomUUID(),session=bytes(),nonce=bytes(),deviceSession=bytes(),ticket=bytes();
    assert.equal(await value(d,'issue_google_challenge($1)',[nonce]),true);
    assert.equal(await value(d,'finish_google_login($1,$2,$3,$4)',[sub,parent,nonce,session]),parent);
    const invite=await value(d,'issue_invite($1,$2)',[parent,ticket]);
    assert.equal(await value(d,'enroll_commercial_device($1,$2,$3,$4)',[invite,ticket,device,deviceSession]),device);
    const link=await value(d,'approve_invite($1,$2)',[invite,parent]);
    assert.ok(link);
    assert.equal(Number(await value(d,'publish_policy($1,$2,0,120,false,127,1320,420,true)',[link,parent])),1);
    const deletionNonce=bytes();
    assert.equal(await value(d,'qa_issue_deletion_challenge($1,$2)',[session,deletionNonce]),true);
    return {sub,parent,device,session,deviceSession,link,deletionNonce};
  }
  const other=await fixture();
  for(let round=0;round<6;round++){
    const f=await fixture(),next=bytes();
    const [one,two,rotated,policy]=await Promise.all([
      value(a,'qa_delete_parent($1,$2,$3)',[f.session,f.sub,f.deletionNonce]),
      value(b,'qa_delete_parent($1,$2,$3)',[f.session,f.sub,f.deletionNonce]),
      c.query('select uid,kind from family_private.rotate_commercial_session($1,$2)',[f.deviceSession,next]),
      value(d,'publish_policy($1,$2,1,60,false,127,1320,420,false)',[f.link,f.parent])
    ]);
    assert.equal([one,two].filter(Boolean).length,1);
    assert.ok(policy===null||Number(policy)===2);
    assert.equal((await admin.query('select 1 from family_private.account_roles where uid in ($1,$2)',[f.parent,f.device])).rows.length,0);
    assert.equal((await admin.query('select 1 from public.family_policies where link_id=$1',[f.link])).rows.length,0);
    assert.equal(await value(a,'qa_release_only_valid($1)',[rotated.rows.length?next:f.deviceSession]),true);
    assert.equal(await value(a,'qa_release_only_valid($1)',[rotated.rows.length?f.deviceSession:next]),false);
    assert.equal((await admin.query('select 1 from public.family_links where id=$1 and active',[other.link])).rows.length,1);
  }
  console.log('PASS six real PostgreSQL four-connection races: one deletion, safe rotation and policy, release-only credential, unrelated family intact');
}finally{
  await Promise.allSettled(clients.map(c=>c.end()));
  if(started)run('pg_ctl','-D',tmp+'/db','-m','fast','-w','stop');
  rmSync(tmp,{recursive:true});
}
