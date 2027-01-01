'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {plan,readback,transact,ownName,model,firmware}=require('../../app/src/staging/assets/router/tplink_acl_contract.js');
const phone='02:00:00:00:00:11', controller='02:00:00:00:00:12', other='02:00:00:00:00:13';
const snapshot=()=>({hardware:model,firmware,mode:'Roteador',identityConfirmed:true,session:'fixture-session',controller,
 clients:[{mac:phone,present:true},{mac:controller,present:true},{mac:other,present:true}],
 acl:{complete:true,enabled:true,defaultAllow:true,rules:[]}});
const request=(block=true,target=phone)=>({session:'fixture-session',target,block});
const rule=(enabled=false)=>({name:ownName(phone),hostMac:phone,hostKind:'single-mac',action:'deny',destination:'any',schedule:'always',protocol:'all',direction:'internet-outbound',enabled});
test('block creates only disabled exact owned rule, confirms before enabling',()=>{const p=plan(snapshot(),request());assert.equal(p.ok,true);assert.deepEqual(p.steps.map(x=>x.kind),['create-disabled','readback-disabled','enable-owned','readback-final']);assert.ok(p.steps.every(x=>x.target===phone));assert.equal(p.trafficVerified,false)});
test('release modifies only the exact owned rule, never global ACL',()=>{const s=snapshot();s.acl.rules=[rule(true),{name:'unrelated',hostMac:other,hostKind:'single-mac'}];const p=plan(s,request(false));assert.deepEqual(p.steps.map(x=>x.kind),['disable-owned','readback-final']);assert.ok(p.steps.every(x=>x.target===phone))});
test('disabled ACL or default-deny never generates enabling global policy',()=>{for(const [k,v] of [['enabled',false],['defaultAllow',false],['complete',false]]){const s=snapshot();s.acl[k]=v;assert.equal(plan(s,request()).ok,false);assert.equal(plan(s,request()).steps.length,0)}});
test('controller and ambiguous device cannot be blocked',()=>{assert.equal(plan(snapshot(),request(true,controller)).ok,false);const s=snapshot();s.clients.push({mac:phone,present:false});assert.equal(plan(s,request()).ok,false)});
test('a DHCP lease without confirmed presence cannot be blocked',()=>{const s=snapshot();s.clients[0].present=false;assert.equal(plan(s,request()).ok,false)});
test('release works when supervised client is disconnected',()=>{const s=snapshot();s.clients=[];s.acl.rules=[rule(true)];assert.equal(plan(s,request(false)).ok,true)});
test('foreign overlapping or wildcard rule refuses action',()=>{for(const r of [{name:'manual-phone',hostMac:phone,hostKind:'single-mac'},{name:'all',hostKind:'any'}]) {const s=snapshot();s.acl.rules=[r];assert.equal(plan(s,request()).ok,false)}});
test('same-name changed shape and duplicate rules refuse edits',()=>{const s=snapshot();s.acl.rules=[{...rule(),action:'allow'}];assert.equal(plan(s,request()).ok,false);s.acl.rules=[rule(),rule()];assert.equal(plan(s,request()).ok,false)});
test('model, firmware, mode, authenticated session and route identity must match',()=>{for(const [k,v] of [['hardware','unknown'],['firmware','unknown'],['mode','AP'],['session','new-session'],['identityConfirmed',false]]){const s=snapshot();s[k]=v;assert.equal(plan(s,request()).ok,false)}});
test('idempotent block/release only needs readback, never repeats writes',()=>{const s=snapshot();s.acl.rules=[rule(true)];assert.deepEqual(plan(s,request()).steps.map(x=>x.kind),['readback-final']);assert.equal(readback(s,request()).ok,true);s.acl.rules=[rule(false)];assert.equal(readback(s,request(false)).ok,true);assert.equal(readback(s,request()).ok,false)});
test('rule readback never masquerades as measured traffic proof',()=>{const s=snapshot();s.acl.rules=[rule(true)];assert.deepEqual(readback(s,request()),{ok:true,reason:'rule-state-only',trafficVerified:false})});

function mockTransport(s,opts={}){
 const calls=[];
 const clone=()=>JSON.parse(JSON.stringify(s));
 return {calls,read:async()=>clone(),
   createDisabled:async step=>{calls.push(step.kind);s.acl.rules.push(rule(false));if(opts.changeSession)s.session='changed';if(opts.loseCreate)throw Error('lost create');},
   enableOwned:async step=>{calls.push(step.kind);s.acl.rules[0].enabled=true;if(opts.loseEnable)throw Error('lost enable');},
   disableOwned:async step=>{calls.push(step.kind);s.acl.rules[0].enabled=false;if(opts.loseDisable)throw Error('lost disable');}};
}
test('transaction creates disabled, reads exact rule, enables then confirms without traffic claim',async()=>{const t=mockTransport(snapshot());const x=await transact(t,request());assert.deepEqual(t.calls,['create-disabled','enable-owned']);assert.deepEqual(x,{ok:true,reason:'rule-state-only',trafficVerified:false})});
test('lost create response stops before enable, leaving rule disabled',async()=>{const s=snapshot(),t=mockTransport(s,{loseCreate:true});const x=await transact(t,request());assert.equal(x.ok,false);assert.deepEqual(t.calls,['create-disabled']);assert.equal(s.acl.rules[0].enabled,false)});
test('lost enable response is read back and never repeated',async()=>{const s=snapshot(),t=mockTransport(s,{loseEnable:true});const x=await transact(t,request());assert.equal(x.ok,true);assert.deepEqual(t.calls,['create-disabled','enable-owned']);assert.equal(x.trafficVerified,false)});
test('session change after creation prevents enable',async()=>{const s=snapshot(),t=mockTransport(s,{changeSession:true});assert.equal((await transact(t,request())).ok,false);assert.deepEqual(t.calls,['create-disabled']);assert.equal(s.acl.rules[0].enabled,false)});
test('release with lost response confirms only exact disable',async()=>{const s=snapshot();s.acl.rules=[rule(true)];const t=mockTransport(s,{loseDisable:true});assert.equal((await transact(t,request(false))).ok,true);assert.deepEqual(t.calls,['disable-owned']);assert.equal(s.acl.rules[0].enabled,false)});
test('global ACL disabled results in no write',async()=>{const s=snapshot();s.acl.enabled=false;const t=mockTransport(s);assert.equal((await transact(t,request())).ok,false);assert.deepEqual(t.calls,[])});
