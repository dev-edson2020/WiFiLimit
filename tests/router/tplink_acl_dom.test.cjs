'use strict';
const {test}=require('node:test'),assert=require('node:assert/strict');
const {JSDOM}=require('jsdom');
const {transport}=require('../../app/src/staging/assets/router/tplink_acl_dom');
const {ownName,model,firmware}=require('../../app/src/staging/assets/router/tplink_acl_contract');
const target='02:00:00:00:00:11',other='02:00:00:00:00:12',name=ownName(target),origin='http://192.168.1.1';
const op=(kind)=>({kind,target,name,origin,route:'lab-wifi',session:'lab-session',explicitIntent:true,challenge:'lab-choice',hostName:name,hostMac:target,hostVerified:true,directionVerified:true,directionValue:'0'});
function lease(){return {hardware:model,firmware,mode:'Roteador',identityConfirmed:true,controller:other,origin,route:'lab-wifi',session:'lab-session',challenge:'lab-choice',aclComplete:true,defaultAllow:true,globalEnabled:false,independentControlVerified:true,authorizedTargets:[target],targetHostExists:false,ownedRuleExists:false,foreignOverlap:false,activationApproved:true};}
function doc(html){
 const d=new JSDOM('<body>'+html+'</body>',{url:origin+'/mainFrame.htm'}).window.document;
 for(const e of d.querySelectorAll('input,select,button'))e.getClientRects=()=>e.hidden?[]:[{}];
 return d;
}
const save='<input id="saveBtn" type="button" value="Salvar">';
const field=(id,max,hidden=false)=>'<input id="'+id+'" type="text" maxlength="'+max+'" '+(hidden?'hidden':'')+'>';
const sel=(id,options)=>'<select id="'+id+'">'+options.map(([label,value])=>'<option value="'+value+'">'+label+'</option>').join('')+'</select>';
const fakeHost=()=>{const d=doc(sel('mode',[['Endereço IP','0'],['Endereço MAC','1']])+field('entryName',15)+field('macAddr',17,true)+['ipStart','ipEnd','portStart','portEnd'].map(id=>field(id,15)).join('')+save);
 d.querySelector('#mode').addEventListener('change',()=>{d.querySelector('#macAddr').hidden=false;for(const id of ['ipStart','ipEnd','portStart','portEnd'])d.querySelector('#'+id).hidden=true;});
 return d;
};
const fakeRule=()=>doc(field('ruleName',15)+sel('internalHostRef',[['Qualquer Host','any:any'],[name,'0:'+name]])+
 sel('externalHostRef',[['Qualquer Host','any:any']])+sel('scheduleRef',[['Qualquer Horário','any']])+sel('action',[['Negar','1'],['Permitir','0']])+
 sel('enable',[['Habilitado','1'],['Desabilitado','0']])+sel('direction',[['Interno','0'],['Externo','1']])+sel('protocol',[['Tudo','3'],['TCP','0'],['UDP','1'],['ICMP','2']])+save);
test('DOM host stage does not submit and consumes receipt exactly once',()=>{
 const d=fakeHost(),s=lease(),t=transport(()=>s);let n=0;d.querySelector('#saveBtn').onclick=()=>n++;
 const p=t.prepare(d,op('create-host'));assert.equal(p.ok,true);assert.equal(n,0);assert.equal(d.querySelector('#macAddr').value,target);
 assert.deepEqual(t.commit(p.receipt),{ok:true,readbackRequired:true});assert.equal(n,1);
 assert.equal(t.commit(p.receipt).ok,false);assert.equal(n,1);
});
test('DOM rule explicitly stages disabled and rejects changed form or route before Save',()=>{
 for(const change of [null,(d,s)=>d.querySelector('#enable').value='1',(d,s)=>s.route='different',(d,s)=>s.globalEnabled=true]){
 const d=fakeRule(),s={...lease(),targetHostExists:true},t=transport(()=>s);let n=0;d.querySelector('#saveBtn').onclick=()=>n++;
 const p=t.prepare(d,op('create-rule-disabled'));assert.equal(p.ok,true);assert.equal(d.querySelector('#enable').value,'0');assert.equal(n,0);
 change?.(d,s);assert.equal(t.commit(p.receipt).ok,!change);assert.equal(n,change?0:1);
 }
});
function ruleList(enabled=false){
 const row=(n,caption,status)=>'<tr><td><input type="checkbox" id="fwid'+n+'"></td><td>'+caption+'</td><td>Host</td><td>Qualquer Host</td><td>Qualquer Horário</td><td>Negar</td><td>'+status+'</td><td>Editar</td></tr>';
 return doc('<input type="checkbox" id="selAll"><table id="fwtbl">'+row(1,name,enabled?'Habilitado':'Desabilitado')+row(2,'Foreign','Desabilitado')+'</table><input type="button" value="Habilitar Selecionado"><input type="button" value="Desabilitar Selecionado">');
}
function owned(enabled){return {name,hostMac:target,hostKind:'single-mac',action:'deny',destination:'any',schedule:'always',protocol:'all',direction:'internet-outbound',ownershipConfirmed:true,enabled};}
test('DOM enable/disable only selects the verified owned row and never the foreign row',()=>{
 for(const enabled of [false,true]){
  const d=ruleList(enabled),s={...lease(),ownedRule:owned(enabled),globalEnabled:true},t=transport(()=>s);let click=0;
  d.querySelector('input[value="'+(enabled?'Desabilitar Selecionado':'Habilitar Selecionado')+'"]').onclick=()=>{assert.equal(d.querySelector('#fwid1').checked,true);assert.equal(d.querySelector('#fwid2').checked,false);click++;};
  const p=t.prepareToggle(d,op(enabled?'disable-owned':'enable-owned'));assert.equal(p.ok,true);
  assert.equal(d.querySelector('#fwid1').checked,false);assert.equal(d.querySelector('#fwid2').checked,false);assert.equal(click,0);
  assert.equal(t.commit(p.receipt).ok,true);assert.equal(click,1);assert.equal(t.commit(p.receipt).ok,false);
 }
});
test('DOM write cannot select controller, foreign rule, different origin or ambiguous selection',()=>{
 const d=ruleList(),s={...lease(),ownedRule:owned(false),globalEnabled:true},t=transport(()=>s);
 let n=0;d.querySelector('input[value="Habilitar Selecionado"]').onclick=()=>n++;
 s.controller=target;assert.equal(t.prepareToggle(d,op('enable-owned')).ok,false);s.controller=other;
 s.ownedRule.ownershipConfirmed=false;assert.equal(t.prepareToggle(d,op('enable-owned')).ok,false);s.ownedRule.ownershipConfirmed=true;
 const p=t.prepareToggle(d,op('enable-owned'));assert.equal(p.ok,true);d.querySelector('#fwid2').checked=true;
 assert.equal(t.commit(p.receipt).ok,false);assert.equal(n,0);
 const foreign=op('enable-owned');foreign.origin='http://192.168.0.1';assert.equal(t.prepareToggle(d,foreign).ok,false);
});

test('interrupted receipt leaves no selection and changed rows cancel commit',()=>{
 for(const mutate of [
   (d,s)=>s.route='other',
   (d,s)=>s.session='other',
   d=>d.querySelector('#fwid2').id='fwid1',
   d=>d.querySelector('#fwtbl').rows[1].cells[6].textContent='Habilitado',
   d=>d.querySelector('#fwtbl').rows[0].cells[4].textContent='Domingo',
   d=>d.querySelector('#fwtbl').rows[0].cells[2].textContent='Other'
 ]){
   const d=ruleList(),s={...lease(),ownedRule:{...owned(false),hostName:'Host'},globalEnabled:true};
   const t=transport(()=>s);let clicks=0;
   d.querySelector('input[value="Habilitar Selecionado"]').onclick=()=>clicks++;
   const p=t.prepareToggle(d,op('enable-owned'));
   assert.equal(p.ok,true);
   assert.equal(d.querySelectorAll(':checked').length,0);
   mutate(d,s);
   assert.equal(t.commit(p.receipt).ok,false);
   assert.equal(t.commit(p.receipt).ok,false);
   assert.equal(clicks,0);
   assert.equal(d.querySelectorAll(':checked').length,0);
 }
});
