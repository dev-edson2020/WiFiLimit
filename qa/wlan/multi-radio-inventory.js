'use strict';

// Read-only QA contract for a multi-radio router. A DHCP lease is not wired
// presence, and an SSID label is not radio identity. Do not export identifiers
// in logs: the records returned here are for local UI reconciliation only.
const mac = value => typeof value === 'string' && /^(?:[0-9A-F]{2}:){5}[0-9A-F]{2}$/.test(value) &&
  value !== '00:00:00:00:00:00' && !(parseInt(value.slice(0,2),16)&1);
const token = value => typeof value === 'string' && value.length > 0 && value.length <= 128;
const count = value => Number.isSafeInteger(value) && value >= 0 && value <= 512;
const incomplete = reason => ({complete:false,reason,devices:[],wifiCount:null});

function reconcileRadios({epoch, expected, observations, leases} = {}) {
  if (!token(epoch) || !Array.isArray(expected) || !expected.length || expected.length > 8 ||
      !Array.isArray(observations) || !Array.isArray(leases)) return incomplete('metadata');
  if (expected.some(r=>!r || !token(r.id) || !['2.4GHz','5GHz','6GHz'].includes(r.band)) ||
      new Set(expected.map(r=>r.id)).size!==expected.length) return incomplete('radio-identity');
  if(observations.length!==expected.length) return incomplete('radio-missing');
  const used=new Set(), associated=new Map();
  for(const sample of observations) {
    if(!sample || sample.epoch!==epoch) return incomplete('stale');
    const radio=expected.find(r=>r.id===sample.id && r.band===sample.band);
    if(!radio || used.has(sample.id))return incomplete('radio-identity');
    used.add(sample.id);
    if(sample.complete!==true || !count(sample.total) || !Array.isArray(sample.rows) ||
       sample.rows.length!==sample.total) return incomplete('count-mismatch');
    const inRadio=new Set();
    for(const row of sample.rows) {
      if(!row || !mac(row.mac) || typeof row.associated!=='boolean' || inRadio.has(row.mac))
        return incomplete('ambiguous-row');
      inRadio.add(row.mac);
      if(row.associated) {
        // An apparent simultaneous association can be a roaming race. Requery
        // rather than reporting either band as authoritative or counting twice.
        if(associated.has(row.mac))return incomplete('roaming-race');
        associated.set(row.mac,{id:row.mac,connection:'wifi',band:radio.band,radio:radio.id});
      }
    }
  }
  const leased=new Set();
  for(const lease of leases) {
    if(!lease || !mac(lease.mac) || leased.has(lease.mac))return incomplete('ambiguous-lease');
    leased.add(lease.mac);
    if(!associated.has(lease.mac))associated.set(lease.mac,{id:lease.mac,connection:'dhcp-only'});
  }
  return {complete:true,reason:null,wifiCount:[...associated.values()].filter(d=>d.connection==='wifi').length,
    wiredCount:null,devices:[...associated.values()]};
}

module.exports={reconcileRadios};
