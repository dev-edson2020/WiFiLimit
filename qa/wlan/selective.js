'use strict';
// Not packaged by Android. Trusted native adapter supplies normalized complete
// observations and one atomic edit-if-unchanged operation, never a bulk write.
const same=(a,b)=>JSON.stringify(a)===JSON.stringify(b);
const text=x=>typeof x==='string' && x.trim()!=='';
const mac=x=>typeof x==='string' && /^[0-9A-F][02468ACE](:[0-9A-F]{2}){5}$/.test(x) &&
  x!=='00:00:00:00:00:00';
const unique=xs=>new Set(xs).size===xs.length;
function inventory(s,auth,adapter){
  if(!s || !auth || !adapter.matches(s) || s.authenticated!==true ||
     !text(s.route)||!text(s.session)||!text(s.ssid)||!text(s.radio)||
     !mac(auth.target)||!mac(auth.controller)||auth.target===auth.controller||
     !['route','session','radio','ssid','controller'].every(k=>s[k]===auth[k])||
     auth.isolated!==true || auth.independentRecovery!==true || auth.backupVerified!==true ||
     auth.authorized!==true || typeof auth.block!=='boolean' ||
     s.enabled!==true || s.mode!=='deny' || s.singleSSID!==true ||
     s.complete!==true || s.more!==false || !Array.isArray(s.entries) ||
     s.entries.length!==s.listCount || s.listCount!==s.renderedCount ||
     !Array.isArray(s.stations)||s.stationCount!==s.stations.length ||
     !s.stations.every(mac)||!unique(s.stations) ||
     !s.entries.every(r=>r && text(r.id) && mac(r.mac) && r.ssid===s.ssid &&
        r.mac!==auth.controller && typeof r.enabled==='boolean' && typeof r.description==='string') ||
     !unique(s.entries.map(r=>r.id))||!unique(s.entries.map(r=>r.mac)))return null;
  const {stations,stationCount,...configuration}=s;
  return {configuration,present:stations.includes(auth.target)};
}
function inspect(s,auth,adapter){
  const observation=inventory(s,auth,adapter);
  if(!observation)return null;
  const row=s.entries.find(r=>r.mac===auth.target);
  // No implicit creation or adoption based on MAC, description or row index.
  if(!row || !text(auth.ownedId) || row.id!==auth.ownedId ||
     row.description!==auth.ownedDescription || auth.ownershipVerified!==true)return null;
  return {...observation,row};
}
const outcome=status=>({status,trafficVerified:false});
async function review(adapter,authorization){
  if(!authorization || !adapter?.permitted?.(authorization))return null;
  const auth=Object.freeze(JSON.parse(JSON.stringify(authorization)));
  if(!adapter.permitted(auth))return null;
  const read=async()=>inspect(JSON.parse(JSON.stringify(await adapter.read())),auth,adapter);
  const previous=await read();
  if(!previous || previous.row.enabled===auth.block || (auth.block&&!previous.present))return null;
  const before=previous.configuration;
  const after={...before,entries:before.entries.map(r=>r===previous.row?{...r,enabled:auth.block}:r)};
  // Receipt is consumed before any await. Rollback only follows a positive
  // complete readback. An unknown outcome always requires manual recovery.
  function receipt(from,to,desired,restoring){
    let used=false;
    return async function confirm(){
      if(used)return outcome('spent');
      used=true;
      try{
        const fresh=await read();
        if(!fresh || !same(fresh.configuration,from) ||
           (desired&&!fresh.present) || !adapter.permitted(auth))return outcome('stale');
        // The adapter must recheck route, epoch, exact form and authorization
        // synchronously at submission. A lost reply must not trigger a retry.
        try{await adapter.editIfUnchanged(auth,JSON.parse(JSON.stringify(from)),desired);}
        catch(_){ /* read back once */ }
        const final=await read();
        if(!final||!same(final.configuration,to)||!adapter.permitted(auth))return outcome('unconfirmed');
        if(restoring)return outcome('restored');
        return {...outcome('rule-read-back'),rollback:receipt(to,from,!desired,true)};
      }catch(_){return outcome('unconfirmed');}
    };
  }
  return receipt(before,after,auth.block,false);
}
module.exports={review,inspect,inventory};
