import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createStagingWebHandler, makeVercelRuntime } from './staging-web.mjs';
import { createStagingIdentities } from './staging-auth.mjs';
import api from './api/index.mjs';

const now=Date.parse('2026-12-29T16:00:00Z');
function setup(){
  let healthy=true, time=now;
  const seen=[];
  const runtime={endsAt:now+60_000,health:()=>healthy,handle:async req=>{
    seen.push({path:new URL(req.url).pathname,method:req.method,auth:req.headers.get('Authorization'),body:req.method==='POST'?await req.json():null});
    return Response.json({ok:true});
  }};
  return {seen,runtime,setHealth:v=>healthy=v,setTime:t=>time=t,handle:createStagingWebHandler({getRuntime:()=>runtime,clock:()=>time})};
}
const make=(path,init={})=>new Request('https://staging.example'+path,init);
test('web adapter checks health and expiry with no-cache responses',async()=>{
  const s=setup();
  assert.equal((await s.handle(make('/health'))).status,200);
  s.setHealth(false);
  const down=await s.handle(make('/health'));
  assert.equal(down.status,503);assert.deepEqual(await down.json(),{ok:false});
  assert.equal(down.headers.get('Cache-Control'),'no-store');
  s.setHealth(true);s.setTime(s.runtime.endsAt);
  assert.equal((await s.handle(make('/v1/links'))).status,503);
  assert.equal(s.seen.length,0);
});
test('web adapter rejects CORS, unsupported methods and unknown routes',async()=>{
  const s=setup();
  assert.equal((await s.handle(make('/health',{headers:{Origin:'https://evil.invalid'}}))).status,403);
  assert.equal((await s.handle(make('/v1/links',{method:'PUT'}))).status,405);
  assert.equal((await s.handle(make('/v1/unknown'))).status,404);
  assert.equal((await s.handle(make('/health',{method:'POST'}))).status,405);
  assert.equal((await s.handle(make('/api/index?wifilimit_route=/health&wifilimit_route=/v1/links'))).status,404);
  assert.equal(s.seen.length,0);
});
test('original and rewritten paths preserve authorization, method, and JSON body',async()=>{
  const s=setup();
  const init={method:'POST',headers:{Authorization:'Bearer fixture-only','Content-Type':'application/json'},body:JSON.stringify({consent:true})};
  for(const path of ['/v1/register','/api/index?wifilimit_route=%2Fv1%2Fregister'])assert.equal((await s.handle(make(path,init))).status,200);
  assert.deepEqual(s.seen,[0,1].map(()=>({path:'/v1/register',method:'POST',auth:'Bearer fixture-only',body:{consent:true}})));
});
test('runtime rejects administrator integration variables before database access',()=>{
  assert.throws(()=>makeVercelRuntime({DATABASE_URL:'not-permitted'}),/Unscoped marketplace/);
  assert.throws(()=>makeVercelRuntime({POSTGRES_PASSWORD:'not-permitted'}),/Unscoped marketplace/);
});
test('unconfigured deploy returns 503 instead of a fake healthy result',async()=>{
  const response=await api.fetch(make('/health'));
  assert.equal(response.status,503);
  assert.deepEqual(await response.json(),{ok:false});
});
