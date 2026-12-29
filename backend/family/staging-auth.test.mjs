import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createStagingAuthenticator,createStagingIdentities } from './staging-auth.mjs';
import { validateStagingDbUrl } from './staging-db.mjs';
import { parseStagingConfig } from './staging-server.mjs';
import { createFamilyHttpServer } from './transport.mjs';

const now=Date.parse('2026-12-29T15:00:00Z');
const make=()=>createStagingIdentities(now);
test('closed staging: random distinct bearer tokens and server-derived role',async()=>{
  const fixture=make();const auth=createStagingAuthenticator({...fixture,clock:()=>now});
  assert.equal(new Set(fixture.clients.map(c=>c.token)).size,6);
  for(const c of fixture.clients)assert.deepEqual(await auth(c.token),{uid:c.uid,kind:c.kind});
  assert.equal(await auth('a'.repeat(43)),null);
  assert.equal(await auth(fixture.actors[0].digest),null);
  assert.ok(!JSON.stringify(fixture.actors).includes(fixture.clients[0].token));
});
test('expired token and malformed or duplicate identities rejected',async()=>{
  const f=make();let time=now;const auth=createStagingAuthenticator({...f,clock:()=>time});
  time=Date.parse(f.endsAt);assert.equal(await auth(f.clients[0].token),null);
  assert.throws(()=>createStagingAuthenticator({...f,clock:()=>time}));
  assert.throws(()=>createStagingAuthenticator({...f,actors:[f.actors[0],f.actors[0],f.actors[3]],clock:()=>now}));
  assert.throws(()=>createStagingAuthenticator({...f,actors:[{...f.actors[0],token:'secret'},f.actors[3]],clock:()=>now}));
  assert.throws(()=>createStagingAuthenticator({...f,endsAt:new Date(now+8*86400000).toISOString(),clock:()=>now}));
});
test('database URL is dedicated and secure, runtime cannot use owner',()=>{
  const base='postgresql://family_api:testpassword@db.oregon-postgres.render.com:5432/wifilimit_staging';
  assert.equal(validateStagingDbUrl(base+'?sslmode=require',{runtime:true}).search,'');
  assert.throws(()=>validateStagingDbUrl(base+'?sslmode=disable',{runtime:true}));
  assert.throws(()=>validateStagingDbUrl(base+'?sslmode=require&sslcert=foo',{runtime:true}));
  assert.throws(()=>validateStagingDbUrl(base.replace('family_api','postgres'),{runtime:true}));
  assert.throws(()=>validateStagingDbUrl(base.replace('wifilimit_staging','meu-plantao'),{runtime:true}));
  assert.throws(()=>validateStagingDbUrl(base.replace('db.oregon-postgres.render.com','example.invalid'),{runtime:true}));
  const neon=base.replace('db.oregon-postgres.render.com','ep-fixture.us-east-2.aws.neon.tech');
  assert.equal(validateStagingDbUrl(neon+'?sslmode=require&channel_binding=require',{runtime:true}).search,'');
  assert.throws(()=>validateStagingDbUrl(neon+'?sslmode=require&channel_binding=disable',{runtime:true}));
});
test('staging service requires explicit enablement, TLS, expiry and no production credentials',()=>{
  const f=make();
  const env={FAMILY_STAGING_ENABLED:'true',FAMILY_BEHIND_TLS_PROXY:'true',
    FAMILY_STAGING_DATABASE_URL:'postgresql://family_api:testpassword@db.oregon-postgres.render.com/wifilimit_staging',
    FAMILY_STAGING_ACTORS_JSON:JSON.stringify(f.actors),FAMILY_STAGING_END_AT:f.endsAt};
  assert.equal(parseStagingConfig(env,()=>now).port,8080);
  assert.throws(()=>parseStagingConfig({...env,FAMILY_STAGING_ENABLED:'false'},()=>now));
  assert.throws(()=>parseStagingConfig({...env,FAMILY_BEHIND_TLS_PROXY:'false'},()=>now));
  assert.throws(()=>parseStagingConfig({...env,FAMILY_STAGING_ADMIN_URL:'secret'},()=>now));
  assert.throws(()=>parseStagingConfig({...env,FAMILY_DATABASE_URL:'other-app-secret'},()=>now));
});
test('health check does not show healthy when database unavailable',async()=>{
  let ready=false;
  const server=createFamilyHttpServer(async()=>new Response('{}'),{healthCheck:()=>ready});
  await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
  try{
    const url='http://127.0.0.1:'+server.address().port+'/health';
    const down=await fetch(url);assert.equal(down.status,503);assert.deepEqual(await down.json(),{ok:false});
    ready=true;const up=await fetch(url);assert.equal(up.status,200);assert.deepEqual(await up.json(),{ok:true});
  }finally{await new Promise(resolve=>server.close(resolve));}
});
