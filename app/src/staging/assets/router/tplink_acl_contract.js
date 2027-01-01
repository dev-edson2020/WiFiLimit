'use strict';

/**
 * Selective ACL transaction policy for an already-authenticated TL-WR840N BR V6.
 * Pure planner: no HTTP, DOM mutation or router commands. Never enables global ACL,
 * changes default policy, edits other rules or targets the controlling handset.
 * The transport adapter must independently validate each vendor read/write and
 * real Internet traffic before presenting a confirmed block to the user.
 */
const model='TL-WR840N v6 00000006';
const firmware='0.9.1 3.16 v004c.0 Build 171225 Rel.78450n';
const mac=value=>{
  const x=String(value??'').trim().toUpperCase().replace(/-/g,':');
  return /^(?:[0-9A-F]{2}:){5}[0-9A-F]{2}$/.test(x) &&
    x!=='00:00:00:00:00:00' && (parseInt(x.slice(0,2),16)&1)===0 ? x:null;
};
const ownName=m=>'WFL-'+m.replace(/:/g,'');
const reject=reason=>({ok:false,reason,steps:[]});
function plan(snapshot, request) {
  if (!snapshot || !request || snapshot.hardware!==model || snapshot.firmware!==firmware ||
      snapshot.mode!=='Roteador' || snapshot.identityConfirmed!==true ||
      typeof snapshot.session!=='string' || !snapshot.session ||
      request.session!==snapshot.session) return reject('identity-or-session-unverified');
  const target=mac(request.target), controller=mac(snapshot.controller);
  if (!target || (request.block && (!controller || target===controller))) return reject('controller-or-target-unverified');
  if (typeof request.block!=='boolean') return reject('invalid-action');
  if (request.block && (!Array.isArray(snapshot.clients) || snapshot.clients.filter(c=>mac(c.mac)===target && c.present===true).length!==1 ||
      snapshot.clients.filter(c=>mac(c.mac)===target).length!==1)) return reject('target-not-uniquely-present');
  const acl=snapshot.acl;
  if (!acl || acl.complete!==true || !Array.isArray(acl.rules)) return reject('acl-incomplete');
  if (acl.enabled!==true || acl.defaultAllow!==true) return reject('manual-router-setup-required');
  const name=ownName(target);
  const own=acl.rules.filter(r=>r.name===name);
  if (own.length>1) return reject('duplicate-owned-rule');
  const exact=r=>r.name===name && mac(r.hostMac)===target && r.hostKind==='single-mac' &&
    r.action==='deny' && r.destination==='any' && r.schedule==='always' &&
    r.protocol==='all' && r.direction==='internet-outbound' && typeof r.enabled==='boolean';
  if (own.length && !exact(own[0])) return reject('owned-rule-shape-changed');
  for (const r of acl.rules) {
    if (r.name===name) continue;
    // Refuse wildcard, malformed or overlapping policies. No inference of precedence.
    if (!r.name || !mac(r.hostMac) || r.hostKind!=='single-mac' || mac(r.hostMac)===target)
      return reject('foreign-conflicting-rule');
  }
  const current=own[0];
  const steps=[];
  if(request.block && !current) {
    steps.push({kind:'create-disabled',name,target,action:'deny',destination:'any',schedule:'always',protocol:'all',direction:'internet-outbound'});
    steps.push({kind:'readback-disabled',name,target});
    steps.push({kind:'enable-owned',name,target});
  } else if (request.block && !current.enabled) {
    steps.push({kind:'enable-owned',name,target});
  } else if (!request.block && current?.enabled) {
    steps.push({kind:'disable-owned',name,target});
  }
  steps.push({kind:'readback-final',name,target,expectedEnabled:request.block});
  // Even complete rule readback does not prove Internet traffic changed.
  return {ok:true,name,target,session:snapshot.session,expectedEnabled:request.block,steps,trafficVerified:false};
}
function readback(snapshot,request){
  const p=plan(snapshot,request);
  if(!p.ok) return {ok:false,reason:p.reason,trafficVerified:false};
  return {ok:p.steps.length===1,reason:p.steps.length===1?'rule-state-only':'rule-not-confirmed',trafficVerified:false};
}
if (typeof module!=='undefined') module.exports={plan,readback,mac,ownName,model,firmware};
