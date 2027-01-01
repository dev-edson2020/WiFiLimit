'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {planSetup}=require('../../app/src/staging/assets/router/tplink_acl_setup');
const {model,firmware}=require('../../app/src/staging/assets/router/tplink_acl_contract');
const target='02:00:00:00:00:11',controller='02:00:00:00:00:12';
const snapshot=()=>({hardware:model,firmware,mode:'Roteador',identityConfirmed:true,route:'fixture-route',session:'fixture-session',
  controller,independentControlVerified:true,clients:[{mac:target,present:true},{mac:controller,present:true}],hostsComplete:true,hosts:[],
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
 s=>s.independentControlVerified=false,s=>s.hostsComplete=false,s=>s.route='other',s=>s.clients[0].present=false,s=>s.hosts=[{name:'duplicate',mac:target,kind:'range'}]]){
 const s=snapshot();mutate(s);const result=planSetup(s,intent());assert.equal(result.ok,false);assert.deepEqual(result.steps,[]);
 }
 const r=intent();r.approvedGlobalActivation=false;assert.deepEqual(planSetup(snapshot(),r).steps,[]);
});
