'use strict';
const {mac, plan, ownName} = require('./tplink_acl_contract.js');

// Only native, independently corroborated inventory may be used here.
// Counts from the display reader are deliberately insufficient.
function authorize(s, request) {
  if (!s || !request || !['enable-owned','disable-owned'].includes(request.kind) ||
      s.globalEnabled !== true || s.defaultAllow !== true || s.aclComplete !== true ||
      s.allPagesVerified !== true || s.hostsComplete !== true || s.directionVerified !== true ||
      s.independentControlVerified !== true || s.foreignOverlap !== false ||
      !Array.isArray(s.hosts) || !Array.isArray(s.rules) || !Array.isArray(s.clients) ||
      !Array.isArray(s.authorizedTargets) || s.authorizedTargets.length !== 1) return false;
  const target = mac(request.target), controller = mac(s.controller);
  if (!target || !controller || target === controller || mac(s.authorizedTargets[0]) !== target ||
      request.name !== ownName(target) || !s.ownedRule || request.explicitIntent !== true ||
      !['session','origin','route','challenge'].every(k => typeof s[k] === 'string' && s[k] && request[k] === s[k])) return false;
  const unique = (list, key) => {
    const keys = list.map(key);
    return keys.every(Boolean) && new Set(keys).size === keys.length;
  };
  if (!unique(s.clients,c=>mac(c?.mac)) || !s.clients.some(c=>mac(c.mac)===target && c.present===true && c.associated===true) ||
      !unique(s.hosts,h=>h?.name) || !unique(s.hosts,h=>mac(h.mac)) ||
      !unique(s.rules,r=>r?.name) || !unique(s.rules,r=>mac(r.hostMac)) ||
      s.hosts.some(h=>h.kind!=='single-mac') ||
      s.rules.some(r=>!s.hosts.some(h=>h.name===r.hostName && mac(h.mac)===mac(r.hostMac)))) return false;
  const own = s.rules.find(r=>r.name===request.name);
  if (!own || own.ownershipConfirmed!==true || JSON.stringify(own)!==JSON.stringify(s.ownedRule)) return false;
  const p=plan({...s,acl:{complete:true,enabled:true,defaultAllow:true,rules:s.rules}},
    {...request,block:request.kind==='enable-owned'});
  return p.ok && p.steps.length===2 && p.steps[0].kind===request.kind;
}
module.exports={authorize};
