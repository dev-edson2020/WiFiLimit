// Disposable localhost PostgreSQL only. Run from backend/family with native bin argument.
import {execFileSync} from 'node:child_process';
import {writeFileSync,mkdtempSync,readFileSync,rmSync} from 'node:fs';
import {randomUUID,randomBytes} from 'node:crypto';
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
import {createServer} from 'node:net';
const {Client}=createRequire(process.cwd()+'/package.json')('pg');
const tmp=mkdtempSync('/tmp/wflab-renew-');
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
  for(const file of ['schema.prototype.sql','schema.bonus.sql','schema.commercial-auth.sql','qa/schema.account-deletion.qa.sql','qa/schema.session-renewal.qa.sql'])await admin.query(readFileSync(file,'utf8'));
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
  const renew=(client,old,next)=>client.query('select role,session_expires from family_private.qa_renew_session($1,$2)',[old,next]);
  const active=async(value)=>(await admin.query('select digest from family_private.commercial_sessions where digest=$1 and revoked_at is null and expires_at>now()',[value])).rows.length===1;
  for(let round=0;round<6;round++){
    const f=await fixture(), next=bytes(), competitor=bytes();
    // Competing candidate and two duplicate concurrent deliveries.
    const [one,two,three]=await Promise.all([renew(a,f.session,next),renew(b,f.session,next),renew(c,f.session,competitor)]);
    assert.equal(one.rows.length,two.rows.length);
    assert.equal(Number(one.rows.length>0)+Number(three.rows.length>0),1);
    if(one.rows.length)assert.deepEqual(one.rows,two.rows);
    const winner=one.rows.length?next:competitor,loser=one.rows.length?competitor:next;
    assert.equal(await active(f.session),false);
    assert.equal(await active(winner),true);
    assert.equal(await active(loser),false);
    const response=await renew(d,f.session,winner);
    assert.deepEqual(response.rows,one.rows.length?one.rows:three.rows);
    assert.equal((await renew(d,f.session,loser)).rows.length,0);
    // Revoke candidate; old receipt must not restore it.
    await d.query("update family_private.commercial_sessions set revoked_at=clock_timestamp() where digest=$1",[winner]);
    assert.equal((await renew(d,f.session,winner)).rows.length,0);
    assert.equal(await active(other.session),true);
  }
  console.log('PASS six PostgreSQL rotation races: exactly one candidate, same-pair replay idempotent, competing and revoked candidates denied');

}finally{
  await Promise.allSettled(clients.map(c=>c.end()));
  if(started)run('pg_ctl','-D',tmp+'/db','-m','fast','-w','stop');
  rmSync(tmp,{recursive:true});
}
