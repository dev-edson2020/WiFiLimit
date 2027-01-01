'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {planSetup}=require('../../app/src/staging/assets/router/tplink_acl_setup');
const {model,firmware}=require('../../app/src/staging/assets/router/tplink_acl_contract');
const target='02:00:00:00:00:11',controller='02:00:00:00:00:12';
const snapshot=()=>({hardware:model,firmware,mode:'Roteador',identityConfirmed:true,route:'fixture-route',session:'fixture-session',
  controller,directionVerified:true,independentControlVerified:true,clients:[{mac:target,present:true,associated:true},{mac:controller,present:true}],hostsComplete:true,hosts:[],
  acl:{enabled:false,defaultAllow:true,complete:true,allPagesVerified:true,rules:[]}});
const intent=()=>({target,block:true,route:'fixture-route',session:'fixture-session',approvedGlobalActivation:true});
test('first activation in lab keeps global off until exact host, rule and independent control are verified',()=>{
 const p=planSetup(snapshot(),intent());assert.equal(p.ok,true);
 assert.deepEqual(p.steps.map(s=>s.kind),['create-host','readback-host','create-rule-disabled','readback-rule-disabled',
 'enable-owned-while-global-off','readback-owned-enabled-global-off','verify-independent-control-and-empty-foreign-inventory',
 'enable-global-default-allow','readback-global-and-owned','test-target-and-control-traffic']);
 assert.ok(p.steps.every(s=>s.target===target));assert.equal(p.trafficVerified,false);assert.equal(p.rollback.kind,'disable-only-owned-rule');
});
test('an existing exact host is reused without modifying it',()=>{const s=snapshot();s.hosts=[{name:'test-host',mac:target,kind:'single-mac'}];const p=planSetup(s,intent());assert.equal(p.steps[0].kind,'create-rule-disabled');assert.equal(p.steps[0].hostName,'test-host');});
test('visible-zero, existing rule, wrong defaults, missed pages, controller, and route prevent any setup plan',()=>{
 for(const mutate of [s=>s.acl.allPagesVerified=false,s=>s.acl.complete=false,s=>s.acl.rules=[{name:'foreign'}],s=>s.acl.defaultAllow=false,s=>s.controller=target,
 s=>s.directionVerified=false,s=>s.clients[0].associated=false,s=>s.independentControlVerified=false,s=>s.hostsComplete=false,s=>s.route='other',s=>s.clients[0].present=false,s=>s.hosts=[{name:'duplicate',mac:target,kind:'range'}]]){
 const s=snapshot();mutate(s);const result=planSetup(s,intent());assert.equal(result.ok,false);assert.deepEqual(result.steps,[]);
 }
 const r=intent();r.approvedGlobalActivation=false;assert.deepEqual(planSetup(snapshot(),r).steps,[]);
});

const {runSetupLab}=require('../../app/src/staging/assets/router/tplink_acl_setup');
function driver(opts={}){
 const state=snapshot(),calls=[];const copy=()=>structuredClone(state);
 const requireOwn=()=>assert.equal(state.acl.rules.length,1);
 const d={labOnly:true,calls,read:async()=>copy(),dispatch:async op=>{
   calls.push(op.kind); assert.equal(op.route,state.route);assert.equal(op.session,state.session);
   switch(op.kind){
    case 'create-host':state.hosts.push({name:op.name,mac:op.mac,kind:op.kind==='create-host'?'single-mac':op.kind}); break;
    case 'create-rule-disabled':state.acl.rules.push({...op,enabled:false});break;
    case 'enable-owned-while-global-off':requireOwn();assert.equal(state.acl.enabled,false);state.acl.rules[0].enabled=true;break;
    case 'enable-global-default-allow':requireOwn();assert.equal(state.acl.rules[0].enabled,true);state.acl.enabled=true;break;
    case 'disable-owned':requireOwn();state.acl.rules[0].enabled=false;break;
    case 'restore-global-off':requireOwn();assert.equal(state.acl.rules[0].enabled,false);state.acl.enabled=false;break;
    default:throw Error('unknown');
   }
   if(opts.lose===op.kind)throw Error('lost response');
 },probeTraffic:async({phase})=>{
   const denied=state.acl.enabled&&state.acl.rules.some(r=>r.enabled&&r.hostMac===target);
   return {targetDenied:denied,targetAllowed:!denied,controllerAllowed:true,otherAllowed:!opts.collateral};
 }};
 return {d,state,calls};
}
test('lab transaction proves target deny and restoration while controller and other stay available',async()=>{
 const {d,state,calls}=driver();const r=await runSetupLab(d,intent());
 assert.equal(r.ok,true);assert.equal(r.restoration,'restored');assert.equal(state.acl.enabled,false);assert.equal(state.acl.rules[0].enabled,false);
 assert.deepEqual(calls,['create-host','create-rule-disabled','enable-owned-while-global-off','enable-global-default-allow','disable-owned','restore-global-off']);
});
test('a lost activation response is not repeated and owned rule gets released',async()=>{
 const {d,state,calls}=driver({lose:'enable-global-default-allow'});const r=await runSetupLab(d,intent());
 assert.equal(r.ok,false);assert.equal(r.uncertain,true);assert.equal(state.acl.enabled,false);assert.equal(state.acl.rules[0].enabled,false);
 assert.equal(calls.filter(c=>c==='enable-global-default-allow').length,1);
});
test('collateral loss fails the lab and restores configuration',async()=>{
 const {d,state}=driver({collateral:true});const r=await runSetupLab(d,intent());assert.equal(r.ok,false);assert.equal(r.reason,'traffic-unproven');assert.equal(state.acl.enabled,false);
});
test('non-lab driver is not executed',async()=>{const {d,calls}=driver();d.labOnly=false;assert.equal((await runSetupLab(d,intent())).ok,false);assert.deepEqual(calls,[])});

test('controller change, duplicate presence or unverified direction stops setup before dispatch',async()=>{
 for(const modify of [s=>s.controller=target,s=>s.directionVerified=false,
     s=>s.clients.push({mac:target,present:false}),s=>s.clients[0].associated=false]){
   const {d,state,calls}=driver();
   const read=d.read;let n=0;
   d.read=async()=>{if(++n===2)modify(state);return read();};
   assert.equal((await runSetupLab(d,intent())).ok,false);
   assert.deepEqual(calls,[]);
 }
});
