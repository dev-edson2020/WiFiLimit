// Run from backend/family. Fresh loopback instance with one-use authentication.
import {execFileSync} from 'node:child_process';
import {writeFileSync,mkdtempSync,readFileSync,rmSync} from 'node:fs';
import {randomUUID,randomBytes} from 'node:crypto';
import assert from 'node:assert/strict';
import {createRequire} from 'node:module';
const {Client}=createRequire(process.cwd()+'/package.json')('pg');
const dir=mkdtempSync('/tmp/wflab-');
const run=(cmd,...args)=>execFileSync(process.argv[2]+'/'+cmd,args,{env:{PATH:'/usr/bin:/bin',LC_ALL:'C'},timeout:20000});
let started=false;
const password=randomBytes(32).toString('hex');
writeFileSync(dir+'/init',password+'\n',{mode:0o600});
const port=40000+randomBytes(2).readUInt16BE()%15000;
const clients=[1,2].map(()=>new Client({host:'127.0.0.1',password,database:'postgres',user:'lab',port,ssl:false,connectionTimeoutMillis:2000}));
try{
  run('initdb','-D',dir+'/db','--no-sync','-E','UTF8','-U','lab','--auth-local=reject','--auth-host=scram-sha-256','--pwfile='+dir+'/init');
  run('pg_ctl','-D',dir+'/db','-l',dir+'/log','-o',"-c listen_addresses=127.0.0.1 -c unix_socket_directories='' -p "+port,'-w','start');
  started=true;
  await Promise.all(clients.map(c=>c.connect()));
  const q=(sql,params)=>clients[0].query(sql,params);
  const value=async(sql,p)=>(await q('select family_private.'+sql+' as v',p)).rows[0].v;
  console.log((await q('show server_version')).rows);
  await q("create role anon; create role authenticated; create role service_role bypassrls; create role family_backend; create schema auth; create function auth.uid() returns uuid language sql stable as 'select null::uuid';");
  for(const name of ['prototype','bonus','pair-code'])await q(readFileSync('schema.'+name+'.sql','utf8'));
  for(const c of clients)await c.query('set role family_backend');
  const a=randomUUID(),d=randomUUID(),token=randomBytes(32);
  for(const [id,kind] of [[a,'parent'],[d,'device']])assert.ok(await value("register_actor($1,$2,'family-alpha-v1',true)",[id,kind]));
  const i=await value('issue_invite($1,$2)',[a,token]);
  assert.ok(await value('claim_invite($1,$2,$3,true)',[i,d,token]));
  const link=await value('approve_invite($1,$2)',[i,a]);
  await value('publish_policy($1,$2,0,120,true,127,1320,420,true)',[link,a]);
  assert.ok(await value("clock_report($1,$2,1,1,7200,'paused','UTC',(now() at time zone 'UTC')::date,0)",[link,d]));
  const grant=(c,k)=>c.query("select family_private.grant_today($1,$2,1,$3,(now() at time zone 'UTC')::date,30) as v",[link,a,k]).then(r=>r.rows[0].v);
  const keys=clients.map(()=>randomUUID());
  const revisions=await Promise.all(clients.map((c,n)=>grant(c,keys[n])));
  assert.deepEqual(revisions.filter(Boolean),['2']);
  assert.equal(await grant(clients[0],keys[revisions.indexOf('2')]),'2');
  assert.deepEqual((await q('select limit_minutes,bonus_minutes,manual_pause from public.family_policies')).rows,[{limit_minutes:120,bonus_minutes:30,manual_pause:true}]);
  console.log('PASS concurrent requests, replay, unchanged quota and pause');
}finally{

  await Promise.allSettled(clients.map(c=>c.end()));
  if(started)run('pg_ctl','-D',dir+'/db','-m','fast','-w','stop');
  rmSync(dir,{recursive:true});
}
