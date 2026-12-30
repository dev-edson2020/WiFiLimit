import {test,before,after} from 'node:test';
import assert from 'node:assert/strict';
import {randomBytes} from 'node:crypto';
import pg from 'pg';
import {bootstrapCommercialTestDatabase,createCommercialTestBudget,verifyCommercialTestDatabase,LOGIN,DB} from './commercial-test-db.mjs';
import {createScopedQuery} from './transport.mjs';
import {createCommercialTestWebHandler} from './commercial-test-runtime.mjs';
import {createCommercialWebHandler} from './commercial-web.mjs';

let admin,pool,query,budget,handler;
before(async()=>{
  if(process.env.WIFILIMIT_DISPOSABLE_POSTGRES!=='true')throw new Error('Disposable local PostgreSQL fixture required');
  const base={host:'127.0.0.1',port:5432,database:DB,ssl:false};
  admin=new pg.Client({...base,user:'postgres',password:'wifilimit-fixture-only'});await admin.connect();
  const password=randomBytes(32).toString('base64url');await bootstrapCommercialTestDatabase(admin,password);
  pool=new pg.Pool({...base,user:LOGIN,password,max:8});query=createScopedQuery(pool);budget=createCommercialTestBudget(query);
  const handle=createCommercialWebHandler({query,webClientId:'123-fixture.apps.googleusercontent.com',allowedTesterEmail:'adult@example.invalid',allowAttempt:()=>budget('auth')});
  const health=()=>verifyCommercialTestDatabase(pool,query);
  handler=createCommercialTestWebHandler({getRuntime:()=>({endsAt:Date.now()+10000,health,ready:health,budget,handle})});
});
after(async()=>{if(pool)await pool.end();if(admin)await admin.end()});
const post=(path,body)=>new Request('https://fixture.invalid'+path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
test('Postgres real: bootstrap, scoped login, and isolation',async()=>{
  assert.equal(await verifyCommercialTestDatabase(pool,query),true);
  await assert.rejects(()=>bootstrapCommercialTestDatabase(admin,'a'.repeat(43)));
  await assert.rejects(()=>pool.query('select * from family_private.commercial_sessions'));
  await assert.rejects(()=>query('create schema forbidden'));
  assert.equal((await handler(new Request('https://fixture.invalid/health'))).status,200);
  assert.equal((await handler(post('/v1/auth/google/challenge',{}))).status,200);
  assert.equal((await handler(post('/v1/auth/google',{idToken:'invalid',consent:true}))).status,401);
});
test('Postgres real: concurrent instances enforce finite global budget and separate family class',async()=>{
  // Avoid straddling the minute boundary while asserting exact counts.
  const seconds=Number((await admin.query("select extract(second from clock_timestamp()) as seconds")).rows[0].seconds);
  if(seconds>56)await new Promise(resolve=>setTimeout(resolve,Math.ceil((60-seconds)*1000)+100));
  await admin.query("update family_private.commercial_test_budget set used=24,window_start=date_trunc('minute',clock_timestamp()) where bucket='auth'");
  const results=await Promise.all(Array.from({length:12},()=>budget('auth')));
  assert.equal(results.filter(Boolean).length,0);
  await admin.query("update family_private.commercial_test_budget set used=20,window_start=date_trunc('minute',clock_timestamp()) where bucket='auth'");
  const verdicts=await Promise.all(Array.from({length:12},()=>budget('auth')));
  assert.equal(verdicts.filter(Boolean).length,4);
  assert.equal(await budget('family'),true);
  const row=(await admin.query("select used from family_private.commercial_test_budget where bucket='auth'")).rows[0];assert.equal(row.used,24);
  assert.equal((await handler(post('/v1/auth/google/challenge',{}))).status,429);
});
