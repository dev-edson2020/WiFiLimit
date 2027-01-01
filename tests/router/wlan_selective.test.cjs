'use strict';
const test=require('node:test'),assert=require('node:assert/strict');
const {review}=require('../../qa/wlan/selective.js');
const {adapter,editorStatus}=require('../../qa/wlan/wr840n-br.js');
const target='02:00:00:00:00:11';
const auth={target,controller:'02:00:00:00:00:22',route:'lab',session:'test',radio:'one',ssid:'test',
  isolated:true,independentRecovery:true,backupVerified:true,authorized:true,block:true,
  ownedId:'A',ownedDescription:'test',ownershipVerified:true};
const configuration=()=>({hardware:'TL-WR840N v6 00000006',firmware:'0.9.1 3.16 v004c.0 Build 171225 Rel.78450n',
  operation:'Roteador',band:'2.4GHz',listStack:'one',editorStack:'one',authenticated:true,route:'lab',session:'test',radio:'one',ssid:'test',controller:auth.controller,
  enabled:true,mode:'deny',singleSSID:true,complete:true,more:false,renderedCount:2,listCount:2,
  stationCount:1,stations:[target],entries:[{id:'A',mac:target,ssid:'test',description:'test',enabled:false},
  {id:'B',mac:'02:00:00:00:00:33',ssid:'test',description:'other',enabled:true}]});
test('physical writer is absent even with all permissions asserted',async()=>{
  assert.equal(await review(adapter,auth),null);
  assert.equal(adapter.editIfUnchanged,undefined);
  assert.equal(adapter.matches({...configuration(),firmware:'unknown'}),false);
});
test('official form fields are read only and ambiguous selectors fail closed',()=>{
  const {JSDOM}=require('jsdom');
  const w=new JSDOM('<input id="MAC"><input id="desc"><select id="state"><option>A</option><option>B</option></select>',
    {url:'https://wlan.invalid/mainFrame.htm'}).window;
  const d=w.document,s={...configuration(),origin:w.location.origin};
  d.querySelector('#MAC').value=target;d.querySelector('#desc').value='test';
  Object.defineProperty(d,'readyState',{value:'complete'});
  const inspect=()=>editorStatus(d,s,s.entries[0]);
  assert.equal(inspect(),'encoding-unverified');
  const state=d.querySelector('#state');
  state.innerHTML='<option value="1">Enabled</option><option value="2">Disabled</option>';
  assert.equal(inspect(),'state-mismatch');
  state.value='2';assert.equal(inspect(),'state-matched');
  s.editorStack='different';assert.equal(inspect(),'wrong-context');s.editorStack='one';
  d.querySelector('#MAC').value=auth.controller;
  assert.equal(inspect(),'wrong-entry');
  d.body.appendChild(d.querySelector('#state').cloneNode(true));
  assert.equal(inspect(),'ambiguous-editor');w.close();
});
test('one-use review and inverse compare the complete configuration, never overwrite a concurrent edit',async()=>{
  const s=configuration();let writes=0;
  const port={...adapter,permitted:()=>true,read:()=>s,editIfUnchanged(a,expected,on){
    assert.deepEqual(s.entries,expected.entries);writes++;s.entries[0].enabled=on;
  }};
  for(const field of ['isolated','independentRecovery','backupVerified','ownershipVerified','authorized'])
    assert.equal(await review(port,{...auth,[field]:false}),null);
  for(const change of [{enabled:false},{mode:'allow'},{singleSSID:false},{listCount:1},{stations:[],stationCount:0}]){
    assert.equal(await review({...port,read:()=>({...s,...change})},auth),null);
  }
  const apply=await review(port,auth),receipt=await apply();
  assert.equal(receipt.status,'rule-read-back');assert.equal(receipt.trafficVerified,false);
  assert.equal((await apply()).status,'spent');
  assert.equal((await receipt.rollback()).status,'restored');
  assert.deepEqual(s,configuration());
  const second=await (await review(port,auth))();
  s.entries[1].description='external';
  assert.equal((await second.rollback()).status,'stale');
  assert.equal(writes,3);
});

const {offline}=require('../../qa/wlan/wr840n-offline.js');
function fresh(){
  const s=configuration();s.entries.shift();s.listCount=s.renderedCount=1;
  return s;
}
const approval={...auth,createDisabled:true};
test('official editor values stage one disabled row and change only its assigned stack',async()=>{
  const s=fresh(),lab=offline(s,approval),create=lab.createDisabled();
  assert.deepEqual(lab.events(),[]);assert.equal(create(),true);assert.equal(create(),false);
  assert.equal(lab.read().entries[1].enabled,false);
  assert.deepEqual(lab.read().entries[0],s.entries[0]);
  const block=await lab.toggle(true),receipt=await block();
  assert.equal(receipt.status,'rule-read-back');assert.equal(receipt.trafficVerified,false);
  assert.equal(lab.restore(),false);
  lab.changeForTest({stations:[],stationCount:0});
  const release=await lab.toggle(false);
  assert.equal((await release()).status,'rule-read-back');
  assert.deepEqual(lab.events(),[
    {action:'ACT_ADD',state:'2',Enabled:0},{action:'ACT_SET',state:'1',Enabled:1},
    {action:'ACT_SET',state:'2',Enabled:0}]);
  assert.equal(lab.restore(),true);assert.equal(lab.restore(),false);
  assert.deepEqual(lab.read(),{...s,stations:[],stationCount:0});
  assert.equal((await receipt.rollback()).status,'stale');
});
test('rollback restores baseline, refuses concurrent changes and stale review',async()=>{
  const lab=offline(fresh(),approval);assert.ok(lab.createDisabled()());
  const receipt=await (await lab.toggle(true))();
  assert.equal((await receipt.rollback()).status,'restored');
  assert.ok(lab.restore());assert.deepEqual(lab.read(),fresh());
  const second=offline(fresh(),approval);assert.ok(second.createDisabled()());
  const confirm=await second.toggle(true);
  const entries=second.read().entries;entries[0].description='external';
  second.changeForTest({entries});
  assert.equal((await confirm()).status,'stale');
  assert.equal(second.restore(),false);assert.deepEqual(second.read().entries,entries);
});
test('same SSID is insufficient and filter off never triggers initial activation',()=>{
  for(const patch of [{editorStack:'two'},{listStack:'two'},{band:'5GHz'},{singleSSID:false},
      {enabled:false},{mode:'allow'},{complete:false},{listCount:0},{controller:target},
      {stations:[],stationCount:0},{firmware:'unknown'}]){
    const lab=offline({...fresh(),...patch},approval);
    assert.equal(lab.createDisabled(),null);assert.deepEqual(lab.events(),[]);
  }
  assert.equal(offline(configuration(),approval).createDisabled(),null);
  assert.equal(offline(fresh(),auth).createDisabled(),null);
  const lab=offline(fresh(),approval),commit=lab.createDisabled();
  lab.changeForTest({editorStack:'two'});assert.equal(commit(),false);
  assert.deepEqual(lab.events(),[]);
});
