'use strict';
// Lab-only activation planning. This has no router/network implementation.
// A physical writer must be independently verified before using this plan.
const {mac,ownName,model,firmware}=require('./tplink_acl_contract.js');
const reject=reason=>({ok:false,reason,steps:[]});
function planSetup(snapshot,request) {
  if(!snapshot || !request || snapshot.hardware!==model || snapshot.firmware!==firmware ||
      snapshot.mode!=='Roteador' || snapshot.identityConfirmed!==true ||
      !snapshot.session || snapshot.session!==request.session ||
      !snapshot.route || snapshot.route!==request.route) return reject('identity-or-route');
  if(request.approvedGlobalActivation!==true || request.block!==true ||
      snapshot.independentControlVerified!==true || snapshot.directionVerified!==true) return reject('activation-not-authorized');
  const target=mac(request.target),controller=mac(snapshot.controller);
  if(!target || !controller || target===controller) return reject('controller-or-target');
  if(!Array.isArray(snapshot.clients) || snapshot.clients.filter(c=>mac(c.mac)===target).length!==1 ||
      !snapshot.clients.some(c=>mac(c.mac)===target && c.present===true && c.associated===true)) return reject('target-not-associated');
  const acl=snapshot.acl;
  // A visible zero is not proof of an empty inventory. Full pagination and
  // all supported rule types must be confirmed by the driver.
  if(!acl || acl.complete!==true || acl.allPagesVerified!==true ||
      acl.enabled!==false || acl.defaultAllow!==true || !Array.isArray(acl.rules) ||
      acl.rules.length!==0 || !Array.isArray(snapshot.hosts) || snapshot.hostsComplete!==true)
    return reject('global-activation-unsafe');
  const names=new Set(),addresses=new Set();
  for(const h of snapshot.hosts) {
    const address=mac(h.mac);
    if(!address || h.kind!=='single-mac' || !h.name || names.has(h.name) || addresses.has(address))
      return reject('host-inventory-ambiguous');
    names.add(h.name);addresses.add(address);
  }
  const name=ownName(target),host=snapshot.hosts.find(h=>mac(h.mac)===target);
  if(!host && names.has(name)) return reject('host-name-conflict');
  const hostName=host?.name||name;
  const owned={name,target,hostName,hostKind:'single-mac',action:'deny',destination:'any',schedule:'always',protocol:'all',direction:'internet-outbound'};
  const steps=[
    ...(!host?[{kind:'create-host',name:hostName,target},{kind:'readback-host',name:hostName,target}]:[]),
    {kind:'create-rule-disabled',...owned},
    {kind:'readback-rule-disabled',...owned},
    {kind:'enable-owned-while-global-off',...owned},
    {kind:'readback-owned-enabled-global-off',...owned},
    {kind:'verify-independent-control-and-empty-foreign-inventory',...owned},
    {kind:'enable-global-default-allow',...owned},
    {kind:'readback-global-and-owned',...owned},
    {kind:'test-target-and-control-traffic',...owned}
  ];
  return {ok:true,steps,session:request.session,route:request.route,trafficVerified:false,
      rollback:{kind:'disable-only-owned-rule',name,target,requiresVerifiedOwnership:true}};
}

// Execute only against a lab driver. No physical dispatch implementation is provided.
// Never retry a write whose response was lost; read back to establish state or stop.
async function runSetupLab(driver, request) {
  const fail=(reason,extra={})=>({ok:false,reason,trafficVerified:false,...extra});
  if(!driver || driver.labOnly!==true || typeof driver.read!=='function' ||
     typeof driver.dispatch!=='function' || typeof driver.probeTraffic!=='function') return fail('lab-driver-required');
  const clone=()=>driver.read();
  let baseline,p;
  try {baseline=await clone();p=planSetup(baseline,request);}catch(_){return fail('preflight-read');}
  if(!p.ok)return fail(p.reason);
  const target=mac(request.target),controller=mac(baseline.controller),name=ownName(target),existing=baseline.hosts.find(h=>mac(h.mac)===target);
  const hostName=existing?.name||name;
  const host={name:hostName,mac:target,kind:'single-mac'};
  const rule={name,hostMac:target,hostRef:hostName,hostKind:'single-mac',action:'deny',destination:'any',schedule:'always',
      protocol:'all',direction:'internet-outbound',ownershipConfirmed:true};
  const json=x=>JSON.stringify(x);
  const exactRule=(r,enabled)=>!!r && Object.entries(rule).every(([k,v])=>(k==='hostMac'?mac(r[k]):r[k])===v) && r.enabled===enabled;
  const baseHosts=baseline.hosts.map(h=>({name:h.name,mac:mac(h.mac),kind:h.kind})).sort((a,b)=>a.name.localeCompare(b.name));
  const sameRoute=s=>s && s.route===request.route && s.session===request.session && s.identityConfirmed===true &&
      mac(s.controller)===controller && s.independentControlVerified===true && s.directionVerified===true &&
      s.hardware===model && s.firmware===firmware && s.mode==='Roteador' && s.acl?.complete===true &&
      s.acl?.allPagesVerified===true && s.hostsComplete===true && s.acl.defaultAllow===true &&
      Array.isArray(s.hosts) && Array.isArray(s.acl.rules);
  const hostInventory=(s,added)=>json(s.hosts.map(h=>({name:h.name,mac:mac(h.mac),kind:h.kind})).sort((a,b)=>a.name.localeCompare(b.name)))===
      json([...baseHosts,...(!existing&&added?[host]:[])].sort((a,b)=>a.name.localeCompare(b.name)));
  const read=async predicate=>{const s=await clone();if(!sameRoute(s)||!predicate(s))throw Error('readback');return s;};
  let added=!!existing, ruleState=null, global=false, uncertain=false;
  const valid=(s,expectHost=added,expectRule=ruleState,expectGlobal=global)=>hostInventory(s,expectHost)&&
      s.acl.enabled===expectGlobal && (expectRule===null?s.acl.rules.length===0:s.acl.rules.length===1&&exactRule(s.acl.rules[0],expectRule)) &&
      s.independentControlVerified===true;
  const write=async(op,expected)=>{
    await read(s=>valid(s) && Array.isArray(s.clients) &&
      s.clients.filter(c=>mac(c.mac)===target).length===1 &&
      s.clients.some(c=>mac(c.mac)===target && c.present===true && c.associated===true));
    try {await driver.dispatch(Object.freeze({...op,route:request.route,session:request.session}));}
    catch(_){uncertain=true;}
    const s=await read(expected);
    if(uncertain)throw Error('uncertain-write-confirmed');
    return s;
  };
  let restoration='not-needed';
  async function restore() {
    // Do not guess at ownership or reconnect in a new session. With a verified
    // same-session exact rule, release only that rule. Restore global off only
    // if the full host/rule inventory is still exclusively our test transaction.
    let s;
    try {s=await clone();if(!sameRoute(s))return 'requires-operator';
      const owned=s.acl.rules.filter(r=>r.name===name);
      if(owned.length!==1 || (!exactRule(owned[0],true)&&!exactRule(owned[0],false))) return s.acl.enabled?'requires-operator':'no-active-owned-rule';
      if(owned[0].enabled){
        try{await driver.dispatch(Object.freeze({kind:'disable-owned',name,target,route:request.route,session:request.session}));}catch(_){}
        s=await read(x=>x.acl.rules.filter(r=>r.name===name&&exactRule(r,false)).length===1);
      }
      if(s.acl.enabled && s.acl.rules.length===1 && hostInventory(s,true)){
        try{await driver.dispatch(Object.freeze({kind:'restore-global-off',route:request.route,session:request.session}));}catch(_){}
        await read(x=>!x.acl.enabled&&x.acl.rules.length===1&&exactRule(x.acl.rules[0],false));
      }else if(s.acl.enabled)return 'owned-released-global-unchanged';
      return 'restored';
    }catch(_){return 'requires-operator';}
  }
  try {
    if(!existing){await write({...host,kind:'create-host'},s=>valid(s,true,null,false));added=true;}
    await write({kind:'create-rule-disabled',...rule},s=>valid(s,true,false,false));ruleState=false;
    await write({kind:'enable-owned-while-global-off',...rule},s=>valid(s,true,true,false));ruleState=true;
    await write({kind:'enable-global-default-allow'},s=>valid(s,true,true,true));global=true;
    const blocked=await driver.probeTraffic({target,controller,phase:'blocked'});
    const verified=blocked?.targetDenied===true&&blocked?.controllerAllowed===true&&blocked?.otherAllowed===true;
    restoration=await restore();
    if(restoration!=='restored')return fail('rollback-unconfirmed',{restoration});
    const released=await driver.probeTraffic({target,controller,phase:'released'});
    if(!verified || released?.targetAllowed!==true || released?.controllerAllowed!==true || released?.otherAllowed!==true)
        return fail('traffic-unproven',{restoration});
    return {ok:true,reason:'lab-traffic-only',trafficVerified:true,restoration};
  }catch(_){restoration=await restore();return fail('setup-stopped',{restoration,uncertain});}
}
module.exports={planSetup,runSetupLab};

