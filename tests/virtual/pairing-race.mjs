// Local PostgreSQL only: from backend/family, pass absolute path to native bin.
import {execFileSync} from 'node:child_process';
import {writeFileSync,mkdtempSync,readFileSync,rmSync} from 'node:fs';
import {randomUUID,randomBytes} from 'node:crypto';
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
import {createServer} from 'node:net';
const {Client}=createRequire(process.cwd()+'/package.json')('pg');
const tmp=mkdtempSync('/tmp/wflab-pair-');
const password=randomBytes(32).toString('hex');
writeFileSync(tmp+'/password',password+'\n',{mode:0o600});
const run=(cmd,...args)=>execFileSync(process.argv[2]+'/'+cmd,args,{env:{PATH:'/usr/bin:/bin',LC_ALL:'C'},timeout:25000});
const reserve=createServer();
await new Promise((resolve,reject)=>reserve.once('error',reject).listen(0,'127.0.0.1',resolve));
const port=reserve.address().port;
await new Promise(resolve=>reserve.close(resolve));
const clients=Array.from({length:6},()=>new Client({host:'127.0.0.1',port,user:'lab',password,database:'postgres',ssl:false,connectionTimeoutMillis:2000}));
let started=false;
try {
  run('initdb','-D',tmp+'/db','--no-sync','-E','UTF8','-U','lab','--auth-local=reject','--auth-host=scram-sha-256','--pwfile='+tmp+'/password');
  run('pg_ctl','-D',tmp+'/db','-l',tmp+'/log','-o',"-c listen_addresses=127.0.0.1 -c unix_socket_directories='' -p "+port,'-w','start');
  started=true;
  await Promise.all(clients.map(c=>c.connect()));
  const [admin,...sessions]=clients;
  console.log((await admin.query('show server_version')).rows);
  await admin.query("create role anon; create role authenticated; create role service_role bypassrls; create role family_backend; create schema auth; create function auth.uid() returns uuid language sql stable as 'select null::uuid'");
  for(const name of ['prototype','bonus','pair-code'])await admin.query(readFileSync('schema.'+name+'.sql','utf8'));
  for(const c of sessions)await c.query('set role family_backend');
  const value=async(c,sql,args)=>(await c.query('select family_private.'+sql+' as result',args)).rows[0].result;
  const parent=randomUUID(), devices=sessions.map(()=>randomUUID());
  assert.equal(await value(sessions[0],"register_actor($1,'parent','family-alpha-v1',true)",[parent]),true);
  for(let i=0;i<devices.length;i++)assert.equal(await value(sessions[i],"register_actor($1,'device','family-alpha-v1',true)",[devices[i]]),true);
  const digest=randomBytes(32), codeTag=randomBytes(32);
  const invite=await value(sessions[4],'issue_invite($1,$2)',[parent,digest]);
  assert.ok(invite);
  await sessions[4].query('update family_private.invites set short_tag=$2 where id=$1',[invite,codeTag]);
  const claims=(await Promise.all(sessions.slice(0,4).map(async(c,i)=>{
    const outcomes=[];
    for(let attempt=0;attempt<10;attempt++)outcomes.push(await value(c,'claim_short($1,$2)',[devices[i],randomBytes(32)]));
    return outcomes;
  }))).flat();
  assert.equal(claims.filter(x=>x==='not_claimed').length,30);
  assert.equal(claims.filter(x=>x==='rate_limit').length,10);
  assert.equal((await admin.query('select cardinality(attempts) as n from family_private.short_code_budget')).rows[0].n,30);
  assert.equal(await value(sessions[4],'claim_short($1,$2)',[devices[4],codeTag]),'rate_limit');
  assert.equal(await value(sessions[4],'approve_invite($1,$2)',[invite,parent]),null);
  await admin.query("update family_private.short_code_budget set attempts=array_append(array_fill(now()-interval '6 minutes',array[29]),now()-interval '4 minutes') where singleton");
  assert.equal(await value(sessions[4],'claim_short($1,$2)',[devices[4],codeTag]),'claimed');
  assert.equal((await admin.query('select cardinality(attempts) as n from family_private.short_code_budget')).rows[0].n,2);
  assert.ok(await value(sessions[4],'approve_invite($1,$2)',[invite,parent]));
  assert.equal(await value(sessions[4],'claim_short($1,$2)',[devices[4],codeTag]),'not_claimed');
  console.log('PASS 40 claims across four concurrent connections, 30 admitted, 10 globally rate-limited; valid code blocked until old entries expire; approval and replay safe');
} finally {
  await Promise.allSettled(clients.map(c=>c.end()));
  if(started)run('pg_ctl','-D',tmp+'/db','-m','fast','-w','stop');
  rmSync(tmp,{recursive:true});
}
