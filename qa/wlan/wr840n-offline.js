'use strict';
// Synthetic operations on a private copy. No DOM actions, network or injected
// transport. Firmware values are kept separate from the normalized inventory.
const {inventory,review}=require('./selective.js');
const {sameRadio,decode}=require('./wr840n-br.js');
const same=(a,b)=>JSON.stringify(a)===JSON.stringify(b);
function offline(initial,authorization){
  const s=structuredClone(initial),auth=structuredClone(authorization);
  const events=[];
  let own=null,baseline=null,spent=false;
  const port={
    matches:sameRadio,
    permitted:()=>!!own && sameRadio(s),
    read:()=>structuredClone(s),
    editIfUnchanged(a,expected,enabled){
      const fresh=inventory(s,a,port);
      if(!fresh || !same(fresh.configuration,expected) || a.ownedId!==own?.id ||
         a.target!==own.mac || typeof enabled!=='boolean')throw Error('stale');
      const row=s.entries.find(r=>r.id===own.id);
      if(!row || row.mac!==own.mac || row.description!==own.description)throw Error('ownership');
      row.enabled=save(row.id,enabled?'1':'2');
    }
  };
  function save(mainParam,value){
    const enabled=decode(value);
    if(mainParam===null ? enabled || own!==null : !own || mainParam!==own.id)
      throw Error('invalid-editor');
    events.push({action:mainParam===null?'ACT_ADD':'ACT_SET',state:value,Enabled:enabled?1:0});
    return enabled;
  }
  function current(){return inventory(s,auth,port);}
  function createDisabled(){
    const seen=current();
    if(spent || !seen?.present || auth.block!==true || auth.createDisabled!==true ||
        s.entries.some(r=>r.mac===auth.target))return null;
    const description='WL-'+auth.target.replaceAll(':','');
    if(s.entries.some(r=>r.description===description))return null;
    const before=structuredClone(seen.configuration);
    return function confirm(){
      const fresh=current();
      if(spent || !fresh?.present || !same(fresh.configuration,before))return false;
      spent=true;
      // The synthetic backend allocates an ID. No prediction of a physical stack.
      let id='fixture-new';
      while(s.entries.some(r=>r.id===id))id+='-';
      s.entries.push({id,mac:auth.target,ssid:s.ssid,description,enabled:save(null,'2')});
      s.listCount++;s.renderedCount++;
      const after=current()?.configuration;
      const expected={id,mac:auth.target,ssid:s.ssid,description,enabled:false};
      if(!same(after,{...before,entries:[...before.entries,expected],
        listCount:before.listCount+1,renderedCount:before.renderedCount+1}))return false;
      own=expected;baseline=before;
      return true;
    };
  }
  function toggle(block){
    if(!own || typeof block!=='boolean')return null;
    return review(port,{...auth,block,ownershipVerified:true,ownedId:own.id,ownedDescription:own.description});
  }
  function restore(){
    if(!own || !same(current()?.configuration,{...baseline,entries:[...baseline.entries,own],
      listCount:baseline.listCount+1,renderedCount:baseline.renderedCount+1}))return false;
    // Fixture-only cleanup. No vendor delete primitive inferred.
    s.entries=s.entries.filter(r=>r.id!==own.id);
    s.listCount--;s.renderedCount--;own=null;
    return same(current()?.configuration,baseline);
  }
  return {createDisabled,toggle,restore,read:port.read,events:()=>structuredClone(events),
    changeForTest:patch=>Object.assign(s,structuredClone(patch))};
}
module.exports={offline};
