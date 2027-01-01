'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {lab}=require('./wlan_filter_lab.cjs');
const target='02:00:00:00:00:01',controller='02:00:00:00:00:02',ssid='fixture';
const block={target,ssid,block:true},release={...block,block:false};
function seed(){
  return {hardware:'TL-WR840N v6 00000006',firmware:'0.9.1 3.16 v004c.0 Build 171225 Rel.78450n',
    mode:'Roteador',verified:true,session:'lab',route:'isolated',controller,independentControl:true,
    ssid,scope:'single-ssid',acl_en:true,acl_dis:false,deny:true,allow:false,complete:true,more:false,
    total:1,macTbl:[{MAC:'02:00:00:00:00:03',hostSSID:ssid,desc:'existing',state:true}],
    stationTotal:1,stations:[{MAC:target,hostSSID:ssid,associated:true}]};
}
test('Deny stages a disabled entry, verifies each step and allows disconnected release',()=>{
  const f=lab(seed()),commit=f.review(block);
  assert.deepEqual(f.read(),seed());
  assert.deepEqual(commit('disconnect'),{status:'fixture-rule-only',events:['create-disabled','verified','enable','verified'],
    trafficVerified:false,physicalWrite:false});
  assert.equal(commit().status,'spent');
  assert.equal(f.read().macTbl[1].state,true);
  assert.deepEqual(f.review(release)().events,['disable','verified']);
  assert.equal(f.read().macTbl[1].state,false);
  assert.deepEqual(f.read().macTbl[0],seed().macTbl[0]);
  assert.deepEqual(f.review(release)().events,[]);
  assert.equal(f.review(block),null);
});
test('no global enable, allow, uncertain scope, incomplete list or ambiguous target',()=>{
  for(const patch of [{acl_en:false,acl_dis:true},{allow:true,deny:false},{allow:true},{acl_dis:true},
    {deny:false},{verified:false},{firmware:'other'},{hardware:'other'},{mode:'AP'},
    {complete:false},{more:true},{total:0},{stationTotal:0},{independentControl:false},
    {controller:target},{scope:'all'},{stations:[],stationTotal:0},
    {stations:[...seed().stations,...seed().stations],stationTotal:2}]){
    const state={...seed(),...patch},f=lab(state);
    assert.equal(f.review(block),null);assert.deepEqual(f.read(),state);
  }
  for(const patch of [{target:controller},{target:'FF:FF:FF:FF:FF:FF'},{ssid:'guest'},{block:1}])
    assert.equal(lab(seed()).review({...block,...patch}),null);
});
test('foreign entries and lookalikes never confer ownership',()=>{
  const f=lab(seed());f.review(block)();
  assert.equal(lab(f.read()).review(release),null);
  f.simulateChange(s=>s.route='changed');
  assert.equal(f.review(release),null);
  for(const patch of [{hostSSID:'guest'},{MAC:target},{MAC:controller},{desc:'WL-020000000001'}]){
    const s=seed();Object.assign(s.macTbl[0],patch);assert.equal(lab(s).review(block),null);
  }
});
test('precommit reread catches route, session, policy, association and table changes',()=>{
  for(const change of [s=>s.session='next',s=>s.route='next',s=>s.allow=true,
    s=>s.stations[0].associated=false,s=>s.macTbl[0].desc='other']){
    const f=lab(seed()),commit=f.review(block);f.simulateChange(change);
    const before=f.read();assert.equal(commit().status,'stale');assert.deepEqual(f.read(),before);
  }
});
test('rollback removes only the newly staged entry after a known rejection',()=>{
  const f=lab(seed()),r=f.review(block)('reject-enable');
  assert.equal(r.status,'restored');assert.deepEqual(f.read(),seed());
  assert.deepEqual(r.events,['create-disabled','verified','rollback-created']);
});
test('lost response uses readback once, no blind retry or rollback on uncertainty',()=>{
  const f=lab(seed()),r=f.review(block)('lost-response');
  assert.equal(r.status,'fixture-rule-only');assert.equal(f.read().total,2);
  assert.deepEqual(f.review(block)().events,[]);
  for(const fault of ['lost-readback','concurrent-edit']){
    const g=lab(seed()),out=g.review(block)(fault);
    assert.equal(out.status,'unconfirmed');assert.deepEqual(out.events,['create-disabled']);
    assert.equal(g.read().macTbl[1].state,false);assert.equal(g.review(block),null);
  }
});

test('WebView script: cancellation, one-shot review, disconnected release, failures',()=>{
  const vm=require('node:vm'),fs=require('node:fs');
  const make=vm.runInNewContext(fs.readFileSync('app/src/androidTest/assets/wlan_filter_lab.js','utf8')+'\nopenFixture');
  const f=make('disconnect');
  assert.ok(f.prepare(true));f.cancel();assert.equal(f.commit(),'spent');assert.equal(f.inspect().writes,0);
  assert.ok(f.prepare(true));assert.equal(f.commit(),'fixture-rule-only');
  assert.equal(f.inspect().enabled,true);assert.equal(f.inspect().associated,false);
  assert.equal(f.commit(),'spent');assert.ok(f.prepare(false));assert.equal(f.commit(),'fixture-rule-only');
  assert.equal(f.inspect().enabled,false);assert.equal(f.inspect().writes,3);
  assert.equal(make('controller').prepare(true),false);
  for(const [fault,status] of [['stale','stale'],['lost-readback','unconfirmed'],['reject-enable','restored']]){
    const bad=make(fault);assert.ok(bad.prepare(true));assert.equal(bad.commit(),status);
    assert.equal(bad.inspect().enabled,false);
  }
});
