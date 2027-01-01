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
// Physical BR V6 and official emulator have a 15-character host/rule name limit.
const ownName=m=>'WL-'+m.replace(/:/g,'');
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
/**
 * Transport's write methods have restricted signatures and cannot expose a global
 * policy setter. Re-read the exact target and session before every write.
 * A lost write response is not retried. Do not claim traffic was blocked.
 */
async function transact(transport,request) {
  if(!transport || typeof transport.read!=='function') return {ok:false,reason:'transport-unavailable',trafficVerified:false};
  const outcome=(ok,reason)=>({ok,reason,trafficVerified:false});
  let s;
  try { s=await transport.read(); } catch (_) {return outcome(false,'read-unavailable');}
  let p=plan(s,request);
  if(!p.ok) return outcome(false,p.reason);
  const writes={ 'create-disabled':'createDisabled', 'enable-owned':'enableOwned', 'disable-owned':'disableOwned' };
  const seen=new Set();
  // Each successful readback reduces the remaining plan. Maximum two writes.
  for(let attempt=0;attempt<3;attempt++){
    p=plan(s,request);
    if(!p.ok) return outcome(false,p.reason);
    const step=p.steps[0];
    if(step.kind==='readback-final') return outcome(true,'rule-state-only');
    const method=writes[step.kind];
    if(!method || seen.has(step.kind) || typeof transport[method]!=='function') return outcome(false,'write-not-confirmed');
    seen.add(step.kind);
    let uncertain=false;
    try {await transport[method](Object.freeze({...step,session:request.session}));}
    catch (_) { uncertain=true; }
    try {s=await transport.read();} catch (_) {return outcome(false,'write-result-unknown');}
    const next=plan(s,request);
    if(!next.ok) return outcome(false,next.reason);
    if(step.kind==='create-disabled' && next.steps[0].kind!=='enable-owned')
      return outcome(false,'disabled-rule-not-verified');
    if(step.kind==='disable-owned' && !s.acl.rules.some(r=>r.name===p.name && r.enabled===false))
      return outcome(false,'disabled-rule-not-verified');
    if(next.steps[0].kind==='readback-final') return outcome(true,'rule-state-only');
    if(uncertain || seen.has(next.steps[0].kind)) return outcome(false,'write-result-unknown');

  }
  return outcome(false,'write-not-confirmed');
}
// Narrow capability adapter. No production writer is supplied. A future driver
// must compare the route lease at dispatch and prove ownership independently.
function selectiveTransport(driver,request) {
  const intent=Object.freeze({...request});
  let baseline, pending, aborted=false;
  const read=async()=>{
    if(aborted) throw Error("preflight-failed");
    const s=await driver.snapshot();
    if (!s || !s.route || s.route!==intent.route || s.session!==intent.session ||
        !Array.isArray(s.hosts) || !Array.isArray(s.acl?.rules)) throw Error('route-or-inventory');
    const addresses=new Set(), names=new Set();
    for(const host of s.hosts) {
      const address=mac(host.mac);
      if (!address || !host.name || names.has(host.name) || addresses.has(address)) throw Error('host-conflict');
      names.add(host.name); addresses.add(address);
    }
    const target=mac(intent.target);
    if(!target || !addresses.has(target)) throw Error('missing-host');
    const name=ownName(target);
    const own=s.acl.rules.find(r=>r.name===name);
    if(own && (own.ownershipConfirmed!==true || !s.hosts.some(h=>h.name===own.hostRef && mac(h.mac)===target))) throw Error('unverified-owner');
    const inventory=JSON.stringify([s.hosts,s.acl.rules.filter(r=>r.name!==name),s.controller]);
    if(baseline!==undefined && baseline!==inventory) throw Error('inventory-changed');
    baseline=inventory;
    if(pending && (!own || own.enabled!==(pending==='enable-owned'))) throw Error('unexpected-readback');
    pending=null;
    return s;
  };
  const write=kind=>async step=>{
    let s;
    try { s=await read(); } catch(e) { aborted=true; throw e; }
    aborted=true;
    const next=plan(s,intent);
    if(!next.ok || step.kind!==kind || next.steps[0].kind!==kind ||
        next.target!==step.target || step.session!==intent.session) throw Error('stale-intent');
    const host=s.hosts.find(h=>mac(h.mac)===next.target);
    aborted=false;
    pending=kind;
    return driver.dispatch(Object.freeze({...next.steps[0],host:host.name,route:s.route,session:s.session}));
  };
  return {read,createDisabled:write('create-disabled'),enableOwned:write('enable-owned'),disableOwned:write('disable-owned')};
}
if (typeof module!=='undefined') module.exports={selectiveTransport,plan,readback,transact,mac,ownName,model,firmware};
