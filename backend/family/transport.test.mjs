import { test } from 'node:test';
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { createScopedQuery, parseServerConfig, createFamilyHttpServer } from './transport.mjs';

function fakePool({fail=false,rollbackFails=false}={}) {
  const calls=[];let released=false,discard;
  return {
    calls,
    get released(){return released;},
    get discard(){return discard;},
    async connect(){return {
      async query(sql,params) {
        calls.push([sql,params]);
        if(fail&&sql==='select test($1)')throw new Error('database failure');
        if(rollbackFails&&sql==='ROLLBACK')throw new Error('rollback failed');
        return {rows:[{result:'ok'}]};
      },
      release(error){released=true;discard=error;},
    };}
  };
}
const sampleEnv={
  FAMILY_DATABASE_URL:'postgresql://family_api:example-only@db.example:5432/postgres',
  FAMILY_DATABASE_CA_PEM:'-----BEGIN CERTIFICATE-----\nplaceholder\n-----END CERTIFICATE-----',
  FAMILY_SUPABASE_URL:'https://example.supabase.co',
  FAMILY_SUPABASE_PUBLISHABLE_KEY:'sb_publishable_example',
};
test('database transaction scopes family role and always releases client',async()=>{
  const pool=fakePool();const q=createScopedQuery(pool);
  assert.deepEqual(await q('select test($1)', ['bound']),{rows:[{result:'ok'}]});
  assert.deepEqual(pool.calls.map(x=>x[0]),['BEGIN','SET LOCAL ROLE family_backend','select test($1)','COMMIT']);
  assert.deepEqual(pool.calls[2][1],['bound']);assert.equal(pool.released,true);assert.equal(pool.discard,undefined);
});
test('database exception rolls back; failed rollback discards connection',async()=>{
  const pool=fakePool({fail:true});await assert.rejects(()=>createScopedQuery(pool)('select test($1)',['x']));
  assert.equal(pool.calls.at(-1)[0],'ROLLBACK');assert.equal(pool.released,true);assert.equal(pool.discard,undefined);
  const broken=fakePool({fail:true,rollbackFails:true});await assert.rejects(()=>createScopedQuery(broken)('select test($1)',['x']));
  assert.ok(broken.discard instanceof Error);
});
test('server refuses missing credentials, root account or SSL overrides',()=>{
  assert.throws(()=>parseServerConfig({}));
  assert.throws(()=>parseServerConfig({...sampleEnv,FAMILY_DATABASE_URL:'postgresql://postgres:example@db.example/postgres'}));
  assert.throws(()=>parseServerConfig({...sampleEnv,FAMILY_DATABASE_URL:sampleEnv.FAMILY_DATABASE_URL+'?sslmode=disable'}));
  assert.throws(()=>parseServerConfig({...sampleEnv,FAMILY_DATABASE_CA_PEM:''}));
  const c=parseServerConfig(sampleEnv);assert.equal(c.host,'127.0.0.1');assert.equal(c.origin,null);
});
test('server allows only exact HTTPS origin and external bind behind explicit TLS ingress',()=>{
  assert.throws(()=>parseServerConfig({...sampleEnv,FAMILY_WEB_ORIGIN:'*'}));
  assert.throws(()=>parseServerConfig({...sampleEnv,FAMILY_WEB_ORIGIN:'http://unsecure.example'}));
  assert.throws(()=>parseServerConfig({...sampleEnv,FAMILY_BIND_HOST:'0.0.0.0'}));
  assert.equal(parseServerConfig({...sampleEnv,FAMILY_WEB_ORIGIN:'https://panel.example'}).origin,'https://panel.example');
});
test('loopback HTTP adapter authenticates through handler and restricts browser origins',async t=>{
  const handler=async request=>{
    if(request.headers.get('Authorization')!=='Bearer local-fixture')return Response.json({error:'authentication_required'},{status:401});
    return Response.json({ok:true,value:await request.json()});
  };
  const server=createFamilyHttpServer(handler,{allowedOrigin:'https://panel.example'});
  server.listen(0,'127.0.0.1');await once(server,'listening');
  t.after(()=>new Promise(resolve=>server.close(resolve)));
  const url='http://127.0.0.1:'+server.address().port+'/v1/test';
  const bad=await fetch(url,{method:'POST',headers:{Origin:'https://other.example','Content-Type':'application/json'},body:'{}'});
  assert.equal(bad.status,403);assert.equal(bad.headers.get('Access-Control-Allow-Origin'),null);
  const preflight=await fetch(url,{method:'OPTIONS',headers:{Origin:'https://panel.example','Access-Control-Request-Method':'POST','Access-Control-Request-Headers':'authorization,content-type'}});
  assert.equal(preflight.status,204);assert.equal(preflight.headers.get('Access-Control-Allow-Origin'),'https://panel.example');
  const unauth=await fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'});
  assert.equal(unauth.status,401);
  const authorized=await fetch(url,{method:'POST',headers:{Origin:'https://panel.example',Authorization:'Bearer local-fixture','Content-Type':'application/json'},body:'{"test":true}'});
  assert.equal(authorized.status,200);assert.deepEqual(await authorized.json(),{ok:true,value:{test:true}});
});
