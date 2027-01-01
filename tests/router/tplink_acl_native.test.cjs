'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {authorize}=require('../../app/src/staging/assets/router/tplink_acl_native');
const {model,firmware,ownName}=require('../../app/src/staging/assets/router/tplink_acl_contract');
const target='02:00:00:00:00:11',controller='02:00:00:00:00:12',name=ownName(target);
const base={session:'lab',origin:'http://192.168.1.1',route:'fixture',challenge:'choice'};
const request={...base,target,name,kind:'enable-owned',explicitIntent:true};
function scope(){
 const rule={name,hostName:'Host',hostMac:target,hostKind:'single-mac',action:'deny',
   destination:'any',schedule:'always',protocol:'all',direction:'internet-outbound',ownershipConfirmed:true,enabled:false};
 return {...base,hardware:model,firmware,mode:'Roteador',controller,identityConfirmed:true,
   independentControlVerified:true,aclComplete:true,hostsComplete:true,allPagesVerified:true,directionVerified:true,
   defaultAllow:true,globalEnabled:true,foreignOverlap:false,authorizedTargets:[target],
   clients:[{mac:target,present:true,associated:true}],hosts:[{mac:target,name:'Host',kind:'single-mac'}],
   rules:[rule],ownedRule:{...rule}};
}
test('native intent requires an actual state transition in either direction',()=>{
 const s=scope();
 assert.equal(authorize(s,request),true);
 assert.equal(authorize(s,{...request,kind:'disable-owned'}),false);
 s.rules[0].enabled=s.ownedRule.enabled=true;
 assert.equal(authorize(s,{...request,kind:'disable-owned'}),true);
 assert.equal(authorize(s,request),false);
});
test('visible rows and partial inventories never authorize a command',()=>{
 for(const key of Object.keys(scope())){
   const s=scope();delete s[key];assert.equal(authorize(s,request),false,key);
 }
 for(const change of [s=>s.globalEnabled=false,s=>s.controller=target,s=>s.clients[0].associated=false,
   s=>s.clients.push(s.clients[0]),s=>s.rules.push(s.rules[0]),s=>s.hosts.push(s.hosts[0]),
   s=>s.rules[0].hostName='changed',s=>s.authorizedTargets.push(controller),s=>s.foreignOverlap=true,
   s=>s.allPagesVerified=false,s=>s.directionVerified=false,s=>s.firmware='unknown',s=>s.route='changed',
   s=>s.session='expired',s=>s.ownedRule.ownershipConfirmed=false]){
   const s=scope();change(s);assert.equal(authorize(s,request),false,String(change));
 }
});
