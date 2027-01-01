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
      snapshot.independentControlVerified!==true) return reject('activation-not-authorized');
  const target=mac(request.target),controller=mac(snapshot.controller);
  if(!target || !controller || target===controller) return reject('controller-or-target');
  if(!Array.isArray(snapshot.clients) || snapshot.clients.filter(c=>mac(c.mac)===target).length!==1 ||
      !snapshot.clients.some(c=>mac(c.mac)===target && c.present===true)) return reject('target-not-associated');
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
module.exports={planSetup};
