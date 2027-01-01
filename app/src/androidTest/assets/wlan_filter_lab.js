'use strict';
// Offline BR 171225 lab only. No DOM, transport, Android asset or physical lease.
// MAC/desc/state/hostSSID are normalized fixture fields, not wire encodings.
// Only normalized plain JSON crosses the fixture boundary. Reject even
// reordered fields rather than weakening equality on a stale snapshot.
const same=(a,b)=>JSON.stringify(a)===JSON.stringify(b);
const structuredClone=x=>JSON.parse(JSON.stringify(x));
const unicast=x=>typeof x==='string' && /^[0-9A-F][02468ACE](:[0-9A-F]{2}){5}$/.test(x) &&
  x!=='00:00:00:00:00:00';
const text=x=>typeof x==='string' && x.trim().length>0;
const distinct=xs=>new Set(xs).size===xs.length;
function valid(s){
  if(!s || s.hardware!=='TL-WR840N v6 00000006' ||
    s.firmware!=='0.9.1 3.16 v004c.0 Build 171225 Rel.78450n' ||
    s.mode!=='Roteador' || s.verified!==true || !text(s.session) || !text(s.route) ||
    !text(s.ssid) || !unicast(s.controller) || s.independentControl!==true ||
    s.acl_en!==true || s.acl_dis!==false || s.deny!==true || s.allow!==false ||
    s.scope!=='single-ssid' || s.complete!==true || s.more!==false ||
    !Array.isArray(s.macTbl) || s.total!==s.macTbl.length ||
    !Array.isArray(s.stations) || s.stationTotal!==s.stations.length)return false;
  return distinct(s.macTbl.map(r=>r?.MAC)) && distinct(s.stations.map(r=>r?.MAC)) &&
    s.macTbl.every(r=>r && unicast(r.MAC) && r.hostSSID===s.ssid &&
      typeof r.desc==='string' && typeof r.state==='boolean' && r.MAC!==s.controller) &&
    s.stations.every(r=>r && unicast(r.MAC) && r.hostSSID===s.ssid && typeof r.associated==='boolean');
}
function lab(initial){
  let current=structuredClone(initial), owned=null;
  const read=()=>structuredClone(current);
  function review({target,ssid,block}){
    const before=read();
    if(!valid(before)||!unicast(target)||target===before.controller||ssid!==before.ssid||
        typeof block!=='boolean')return null;
    const old=before.macTbl.find(r=>r.MAC===target);
    // Ownership derives only from a successful prior creation in this lab.
    const binding=s=>[s.session,s.route,s.controller,s.ssid];
    if(old ? !same([binding(before),old],owned) : owned!==null || !block)return null;
    const present=s=>s.stations.some(r=>r.MAC===target && r.associated);
    if(block && !old?.state && !present(before))return null;
    const desc='WL-'+target.replaceAll(':','');
    if(!old && before.macTbl.some(r=>r.desc===desc))return null;
    const steps=[];
    let expected=structuredClone(before);
    function stage(kind,change){
      change(expected);
      steps.push({kind,after:structuredClone(expected)});
    }
    if(!old)stage('create-disabled',s=>{
      s.macTbl.push({MAC:target,desc,state:false,hostSSID:ssid});s.total++;
    });
    if(old?.state!==block)stage(block?'enable':'disable',s=>{
      s.macTbl.find(r=>r.MAC===target).state=block;
    });
    // Association may disappear after denial. Never relax the configuration,
    // route, SSID or controller comparison to accommodate that change.
    const matches=(a,b)=>valid(a)&&same({...a,stations:[],stationTotal:0},{...b,stations:[],stationTotal:0});
    let spent=false;
    return function commit(fault=''){
      const events=[];
      const result=status=>({status,events,trafficVerified:false,physicalWrite:false});
      if(spent)return result('spent');
      spent=true;
      let last=before;
      for(const {kind,after} of steps){
        const fresh=read();
        if(!matches(fresh,last)|| (block && !present(fresh)))return result('stale');
        if(fault==='reject-enable' && kind==='enable'){
          if(!old && matches(read(),last)){
            current.macTbl=current.macTbl.filter(r=>r.MAC!==target);
            current.total--;events.push('rollback-created');
            if(matches(read(),before))return result('restored');
          }
          return result('unconfirmed');
        }
        // Apply only the selected change to the independent in-memory table.
        if(kind==='create-disabled'){
          current.macTbl.push({MAC:target,desc,state:false,hostSSID:ssid});current.total++;
        }else current.macTbl.find(r=>r.MAC===target).state=block;
        events.push(kind);
        if(fault==='disconnect' && kind==='enable'){
          current.stations=current.stations.filter(r=>r.MAC!==target);
          current.stationTotal=current.stations.length;
        }
        if(fault==='lost-response')events.push('response-lost');
        if(fault==='concurrent-edit')current.macTbl[0].desc='external';
        if(fault==='lost-readback'||!matches(read(),after))return result('unconfirmed');
        events.push('verified');
        last=after;
      }
      if(!matches(read(),expected))return result('unconfirmed');
      owned=structuredClone([binding(expected),expected.macTbl.find(r=>r.MAC===target)]);
      return result('fixture-rule-only');
    };
  }
  return {read,review,simulateChange:fn=>fn(current)};
}
function openFixture(fault=''){
  const target='02:00:00:00:00:01', ssid='fixture';
  const sim=lab({hardware:'TL-WR840N v6 00000006',firmware:'0.9.1 3.16 v004c.0 Build 171225 Rel.78450n',
    mode:'Roteador',verified:true,session:'lab',route:'isolated',controller:fault==='controller'?target:'02:00:00:00:00:02',
    independentControl:true,ssid,scope:'single-ssid',acl_en:true,acl_dis:false,deny:true,allow:false,
    complete:true,more:false,total:1,macTbl:[{MAC:'02:00:00:00:00:03',hostSSID:ssid,desc:'existing',state:true}],
    stationTotal:1,stations:[{MAC:target,hostSSID:ssid,associated:true}]});
  let pending=null, writes=0;
  return {
    prepare(block){
      pending=sim.review({target,ssid,block});
      return !!pending;
    },
    cancel(){pending=null;},
    commit(){
      const next=pending;pending=null;
      if(!next)return 'spent';
      if(fault==='stale')sim.simulateChange(s=>s.route='changed');
      const r=next(fault);
      writes+=r.events.filter(e=>['create-disabled','enable','disable','rollback-created'].includes(e)).length;
      return r.status;
    },
    inspect(){
      const s=sim.read(),own=s.macTbl.find(r=>r.MAC===target);
      if(!valid(s)||s.macTbl[0].desc!=='existing'||s.macTbl[0].state!==true)return null;
      return {enabled:own?.state===true,writes,associated:s.stationTotal===1};
    }
  };
}
if(typeof module!=='undefined')module.exports={lab,openFixture};
