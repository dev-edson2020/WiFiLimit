'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {reconcileRadios}=require('../../qa/wlan/multi-radio-inventory.js');
const mac=n=>`02:00:00:00:00:${n.toString(16).toUpperCase().padStart(2,'0')}`;
const sample=(band,id,rows,epoch='scan')=>({band,id,rows:rows.map(n=>({mac:mac(n),associated:true})),total:rows.length,complete:true,epoch});
const input=()=>({epoch:'scan',expected:[{id:'r2',band:'2.4GHz'},{id:'r5',band:'5GHz'}],observations:[sample('2.4GHz','r2',[1]),sample('5GHz','r5',[2])],leases:[{mac:mac(1)},{mac:mac(3)}]});
test('both bands reconcile; leases not associated remain unknown, never Ethernet',()=>{
  const result=reconcileRadios(input());
  assert.equal(result.complete,true);assert.equal(result.wifiCount,2);assert.equal(result.wiredCount,null);
  assert.deepEqual(result.devices.map(d=>[d.id,d.connection,d.band]),[[mac(1),'wifi','2.4GHz'],[mac(2),'wifi','5GHz'],[mac(3),'dhcp-only',undefined]]);
});
test('missing or incomplete radio is not proof of a complete network',()=>{
  const v=input();v.observations.pop();assert.equal(reconcileRadios(v).reason,'radio-missing');
  const u=input();u.observations[1].complete=false;assert.equal(reconcileRadios(u).reason,'count-mismatch');
});
test('empty radio requires an independently confirmed zero',()=>{
  const v=input();v.observations[1]=sample('5GHz','r5',[]);assert.equal(reconcileRadios(v).wifiCount,1);
  v.observations[1].total=1;assert.equal(reconcileRadios(v).reason,'count-mismatch');
});
test('mismatched radio identities or stale snapshots never merge',()=>{
  const v=input();v.observations[1].id='r2';assert.equal(reconcileRadios(v).reason,'radio-identity');
  const u=input();u.observations[1].epoch='old';assert.equal(reconcileRadios(u).reason,'stale');
});
test('roaming or duplicate station requires a fresh query',()=>{
  const v=input();v.observations[1]=sample('5GHz','r5',[1]);assert.equal(reconcileRadios(v).reason,'roaming-race');
  const u=input();u.observations[0]=sample('2.4GHz','r2',[1,1]);assert.equal(reconcileRadios(u).reason,'ambiguous-row');
});
test('malformed and duplicate lease records cannot be claimed as wired presence',()=>{
  const v=input();v.leases.push({mac:mac(1)});assert.equal(reconcileRadios(v).reason,'ambiguous-lease');
  const u=input();u.leases.push({mac:'invalid'});assert.equal(reconcileRadios(u).reason,'ambiguous-lease');
});
