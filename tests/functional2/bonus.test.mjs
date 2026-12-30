// Contract prototype only. No routes, credentials, SQL or deployed code.
import {test} from 'node:test';
import assert from 'node:assert/strict';

function ledger(link,zone) {
  const date = new Intl.DateTimeFormat('sv-SE',{timeZone:zone,year:'numeric',month:'2-digit',day:'2-digit'});
  const grants = new Map();
  let latest='';
  function today(now) {
    const day=date.format(now);
    if(day<latest) throw Error('clock');
    latest=day;
    return day;
  }
  function total(now) {
    const day=today(now);
    if(!link.active) return 0;
    return [...grants.values()].filter(v=>v.day===day).reduce((a,v)=>a+v.minutes,0);
  }
  function grant(actor,request,now) {
    if(!link.active || actor.role!=='parent' || actor.id!==link.parent || request.link!==link.id)
      throw Error('forbidden');
    const {key,day,minutes,revision}=request;
    if(!key || day!==today(now) || ![15,30,60].includes(minutes)) throw Error('invalid');
    const prior=grants.get(key);
    if(prior) {
      if(prior.minutes!==minutes || prior.day!==day || prior.revision!==revision) throw Error('conflict');
      return prior;
    }
    if(revision!==link.revision || link.limit+total(now)+minutes>1440) throw Error('conflict');
    const entry=Object.freeze({day,minutes,revision,appliedRevision:++link.revision});
    grants.set(key,entry);
    return entry;
  }
  return {grant,total};
}
const parent={role:'parent',id:'owner'};
const request={link:'linked',key:'one',minutes:30,day:'2026-12-28',revision:7};
const now=new Date('2026-12-29T02:59:59Z'), midnight=new Date('2026-12-29T03:00:00Z');
function setup() {
  const link={id:'linked',parent:'owner',active:true,revision:7,limit:120,manual:true,schedule:true};
  return {link,...ledger(link,'America/Sao_Paulo')};
}
test('only the owner of the active link can grant',()=>{
  const {grant,link,total}=setup();
  for(const actor of [{role:'device',id:'owner'},{role:'parent',id:'other'}])
    assert.throws(()=>grant(actor,request,now),/forbidden/);
  assert.throws(()=>grant(parent,{...request,link:'other'},now),/forbidden/);
  link.active=false;
  assert.throws(()=>grant(parent,request,now),/forbidden/);
  assert.equal(total(now),0);
});
test('retry, conflicts, expiry and clock rollback',()=>{
  const {grant,link,total}=setup();
  const receipt=grant(parent,request,now);
  assert.equal(grant(parent,request,now),receipt);
  assert.throws(()=>grant(parent,{...request,minutes:60},now),/conflict/);
  assert.throws(()=>grant(parent,{...request,key:'two'},now),/conflict/);
  assert.equal(total(now),30);
  assert.deepEqual([link.revision,link.limit,link.manual,link.schedule],[8,120,true,true]);
  assert.equal(total(midnight),0);
  assert.throws(()=>grant(parent,request,midnight),/invalid/);
  assert.throws(()=>total(now),/clock/);
});
test('daily cap and unsupported increments',()=>{
  const {grant,link,total}=setup();
  link.limit=1425;
  assert.throws(()=>grant(parent,request,now),/conflict/);
  assert.throws(()=>grant(parent,{...request,minutes:1},now),/invalid/);
  grant(parent,{...request,minutes:15},now);
  assert.equal(total(now),15);
  link.active=false;
  assert.equal(total(now),0);
});
