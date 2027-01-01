'use strict';
const {test}=require('node:test'),assert=require('node:assert/strict');
const {mac,ownName}=require('../../app/src/staging/assets/router/tplink_acl_contract');
const {hostForm,ruleForm,staged}=require('../../app/src/staging/assets/router/tplink_acl_forms');
const target=mac('02:00:00:00:00:11'),name=ownName(target);
const input=(id,max,visible=true,value='')=>({id,tag:'INPUT',type:'text',max,visible,value});
const save=()=>({id:'saveBtn',tag:'INPUT',type:'button',visible:true});
const select=(id,value,opts)=>({id,value,tag:'SELECT',type:'select-one',visible:true,options:opts.map(([label,value])=>({label,value}))});
const host=(mode='0')=>[select('mode',mode,[['Endereço IP','0'],['Endereço MAC','1']]),input('entryName',15),
 input('macAddr',17,mode==='1'),...['ipStart','ipEnd','portStart','portEnd'].map(id=>input(id,15,mode!=='1')),save()];
const rule=()=>[input('ruleName',15),select('internalHostRef','any:any',[['Qualquer Host','any:any'],[name,'0:'+name]]),
 select('externalHostRef','any:any',[['Qualquer Host','any:any']]),select('scheduleRef','any',[['Qualquer Horário','any']]),
 select('action','1',[['Negar','1'],['Permitir','0']]),select('enable','1',[['Habilitado','1'],['Desabilitado','0']]),
 select('direction','0',[['Interno','0'],['Externo','1']]),select('protocol','3',[['Tudo','3'],['TCP','0'],['UDP','1'],['ICMP','2']]),save()];
const intent=()=>({target,name,hostName:name,hostMac:target,hostVerified:true,directionVerified:true,directionValue:'0'});
test('owned identifiers fit actual emulator max length and preserve all six MAC bytes',()=>{
 assert.equal(name.length,15);assert.equal(name,'WL-020000000011');assert.notEqual(name,ownName('02:00:00:00:00:12'));
});
test('host plan first selects MAC, then fills exact name and address; no submit capability',()=>{
 assert.deepEqual(hostForm(host(),{target,name}),{ok:true,stage:'select-mac',values:{mode:'1'}});
 const fields=host('1'),p=hostForm(fields,{target,name});assert.equal(p.ok,true);assert.equal(p.stage,'fill-host');
 assert.deepEqual(p.values,{entryName:name,macAddr:target});assert.equal(staged(fields,p),false);
 for(const [id,value] of Object.entries(p.values))fields.find(f=>f.id===id).value=value;
 assert.equal(staged(fields,p),true);assert.equal(hostForm(host('1'),{target,name:'arbitrary'}).ok,false);
});
test('rule stages only target host, default any destination/time and explicitly disabled deny',()=>{
 const fields=rule(),p=ruleForm(fields,intent());assert.equal(p.ok,true);
 assert.deepEqual(p.values,{ruleName:name,internalHostRef:'0:'+name,externalHostRef:'any:any',scheduleRef:'any',action:'1',enable:'0',direction:'0',protocol:'3'});
 assert.equal(staged(fields,p),false);for(const [id,value] of Object.entries(p.values))fields.find(f=>f.id===id).value=value;
 assert.equal(staged(fields,p),true);
 fields.find(f=>f.id==='enable').value='1';assert.equal(staged(fields,p),false);
});
test('wrong direction, duplicate hosts, altered options or missing form fail without values',()=>{
 for(const bad of [i=>i.directionVerified=false,i=>i.hostMac='02:00:00:00:00:22',i=>i.hostName='Qualquer Host']){const i=intent();bad(i);assert.equal(ruleForm(rule(),i).ok,false);}
 for(const bad of [f=>f.push({...f[0]}),f=>f.find(x=>x.id==='action').options.reverse()[0].value='1',f=>f.find(x=>x.id==='internalHostRef').options[1].value='any:any',f=>f.pop()]){
  const f=rule();bad(f);const p=ruleForm(f,intent());assert.equal(p.ok,false);assert.equal(p.values,undefined);
 }
});
