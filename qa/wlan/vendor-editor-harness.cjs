'use strict';
// Optional local proof against four reviewed firmware templates. The vendor
// HTML is NOT redistributed. No router, credentials, internet or network API.
// Use only exact known hashes independently extracted from official archives.
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const crypto=require('node:crypto');
const assert=require('node:assert/strict');
const known=new Map([
  ['17999d7c3763f0da53577ed82e1967c8e18b13c7fb98804815c170087f0a4809','wlAcl.htm'],
  ['86d93cfb981b52a8fd299d6c25e091e6ec8afcfcd7165c7edeb0c3c9b6811e0b','wlAcl5G.htm'],
  ['0fba020b1424c53ed36b133e7913071829c251ade382db84a3ffd17fbc373555','wlAcl.htm'],
  ['b19dae430c2d6e51ff066f16e6b0f5b5d3b444a1fb4400a8ad316402aa18870d','wlAcl5G.htm'],
]);
function loadEditor(root,hash){
  assert(known.has(hash),'unknown firmware editor');
  const bytes=fs.readFileSync(path.join(root,hash+'.htm'));
  assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'),hash);
  const html=bytes.toString('utf8');
  const script=html.match(/<script\b[^>]*>([\s\S]*?)<\/script\s*>/i)?.[1];
  assert(script && /function\s+doSave\s*\(/.test(script));
  assert(!/\b(?:fetch|XMLHttpRequest|eval|Function|window|document|process|require|import|WebSocket)\b/.test(script));
  return script;
}
function simulate(editor,scenario){
  // All mock data/functions are created *inside* the fresh context. Only a
  // JSON result crosses out; no host functions or authority are injected.
  const input=JSON.stringify(scenario);
  const script=`'use strict'; const input=${input};
const ACT_GS='GET_LIST',ACT_ADD='ADD_ONE',ACT_SET='SET_ONE',LAN_WLAN_MACTABLEENTRY='WLAN_ENTRY';
const INCLUDE_LAN_WLAN_MSSID=input.multi;
const ERR_WLAN_MAC_FILTER_DESCRIP_INVALID='invalid-description',ERR_WLAN_MAC_CONFLICT='duplicate';
const wlanObj={name:'radio-host',__stack:'expected-radio'};
const events=[],alerts=[];let calls=0;
const controls={MAC:{value:'02:00:00:00:00:11'},desc:{value:'qa-only'},state:{value:input.state},hostSSID:{value:'guest-host'}};
for(const control of Object.values(controls)){control.focus=()=>{};control.select=()=>{};}
const $={mainParam:input.edit?{__stack:'target-row'}:null,id:key=>controls[key],isname:()=>true,mac:()=>false,addLoading:()=>{},removeLoading:()=>{},
  alert:code=>alerts.push(code),each:(items,fn)=>items.forEach((row,i)=>fn.call(row,row,i)),
  act:(action,kind,stack,parent,data)=>{if(kind!==LAN_WLAN_MACTABLEENTRY||![ACT_GS,ACT_ADD,ACT_SET].includes(action))throw Error('unexpected operation');
    events.push({action,kind,stack,parent,data});return action===ACT_GS?input.rows:undefined;},
  exe:cb=>{calls++;return cb(calls===input.errorAt?1:0);},
  loadMain:page=>events.push({action:'DISPLAY',page})};
${editor}\ndoSave({}); JSON.stringify({events,alerts,calls});`;
  return JSON.parse(vm.runInNewContext(script,Object.create(null),{timeout:500,contextCodeGeneration:{strings:false,wasm:false}}));
}
const record={MACAddress:'02:00:00:00:00:11',hostName:'guest-host',__stack:'target-row'};
const other={MACAddress:'02:00:00:00:00:22',hostName:'guest-host',__stack:'other-row'};
const baseline={multi:false,state:'2',edit:false,errorAt:0,rows:[other]};
function verify(editor,returnPage){
  const add=simulate(editor,baseline);
  assert.deepEqual(add.events.map(e=>e.action),['GET_LIST','ADD_ONE','DISPLAY']);
  assert.deepEqual(add.events[1],{action:'ADD_ONE',kind:'WLAN_ENTRY',stack:null,parent:'expected-radio',data:{Enabled:0,Description:'qa-only',MACAddress:record.MACAddress,HostName:'radio-host'}});
  assert.equal(add.events.at(-1).page,returnPage);
  for(const [state,expected] of [['1',1],['2',0]]){
    const edited=simulate(editor,{...baseline,edit:true,state,rows:[record,other],multi:true});
    assert.deepEqual(edited.events.map(e=>e.action),['GET_LIST','SET_ONE','DISPLAY']);
    assert.deepEqual(edited.events[1],{action:'SET_ONE',kind:'WLAN_ENTRY',stack:'target-row',parent:null,data:[`Enabled=${expected}`,`MACAddress=${record.MACAddress}`,'Description=qa-only','HostName=guest-host']});
  }
  const readError=simulate(editor,{...baseline,errorAt:1});
  assert.deepEqual(readError.events.map(e=>e.action),['GET_LIST']);
  const saveError=simulate(editor,{...baseline,errorAt:2});
  assert.deepEqual(saveError.events.map(e=>e.action),['GET_LIST','ADD_ONE']); // result uncertain, no success navigation
  const duplicateMssid=simulate(editor,{...baseline,multi:true,rows:[record,other]});
  assert.deepEqual(duplicateMssid.events.map(e=>e.action),['GET_LIST']);assert.deepEqual(duplicateMssid.alerts,['duplicate']);
  // This is an observed weakness of the vendor FORM, not a desired behavior:
  // the vendor single-SSID flow queues another entry even with existing MAC.
  const duplicateSingle=simulate(editor,{...baseline,rows:[record,other]});
  assert.deepEqual(duplicateSingle.events.map(e=>e.action),['GET_LIST','ADD_ONE','DISPLAY']);
  // A wrapper must also reject an invalid state before invoking the form.
  assert.equal(simulate(editor,{...baseline,state:'3'}).events[1].data.Enabled,0);
}
if(require.main===module){
  const directory=process.argv[2];if(!directory)throw Error('Provide local reviewed editor directory');
  for(const [hash,page] of known){verify(loadEditor(directory,hash),page);console.log(`${hash.slice(0,12)}: 8 offline scenarios verified`);}
  console.log('32 scenarios, 4 known vendor forms; no hardware or traffic certification.');
}
module.exports={verify,loadEditor};
