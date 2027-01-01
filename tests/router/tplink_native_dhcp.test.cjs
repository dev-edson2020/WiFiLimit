'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const script=fs.readFileSync(path.resolve(__dirname,'../../app/src/staging/assets/router/tplink_wr840n_v6.js'),'utf8');
const origin='http://192.168.1.1';
const loc=(pathname='/')=>({origin,pathname,search:'',hash:'',href:origin+pathname});
const element=(text='',extra={})=>({textContent:text,innerText:text,getClientRects:()=>[{}],hasAttribute:key=>key==='onclick',dispatchEvent(){},click(){},...extra});
function doc(pathname, map={}, bodyText='') {
  return {location:loc(pathname),defaultView:{getComputedStyle:()=>({visibility:'visible'})},body:element(bodyText),
    querySelectorAll: key=>map[key]||[],querySelector: key=>(map[key]||[])[0]||null};
}
function execute(document,args) { const fn=vm.runInNewContext(script,{document,location:document.location,Event:class {}});return JSON.parse(JSON.stringify(fn(...args))); }
const headers=['ID','Nome de Cliente','Endereço MAC','IP Atribuído','Tempo Conectado'];
const row=values=>({cells:values.map(v=>element(v))});
const header=row(headers);
const firmware='0.9.1 3.16 v004c.0 Build 171225 Rel.78450n';
function panel(build=firmware) {
  const clicked=[];
  const m={};
  for(const [id,href] of [['#menu_status','#__status.htm'],['#menu_dhcp','#__dhcp.htm'],['#menu_dhcpclient','#__dhcpClient.htm']])
    m[id]=[element('',{tagName:'A',getAttribute: k=>k==='href'?href:null,click:()=>clicked.push(id)})];
  const menu=doc('/MenuRpm.htm',m);
  const top=doc('/frame/top.htm',{},'Roteador Wireless N 300Mbps Número do Modelo TL-WR840N');
  const clientRows=[row(['1','Celular de teste','02:00:00:00:00:01','192.168.1.110','01:00:00']),row(['2','Notebook de teste','02:00:00:00:00:02','192.168.1.111','00:30:00'])];
  const dataMap={'#hostTbl':[element('',{rows:clientRows})],tr:[header,...clientRows]};
  const data=doc('/mainFrame.htm',dataMap,'Status Versão de Firmware: '+build+' Versão de Hardware: TL-WR840N v6 00000006 Modo de Operação: Roteador');
  const root=doc('/',{'frame[name=topFrame],iframe[name=topFrame]':[element('',{contentDocument:top})],'#frame1[name=bottomLeftFrame]':[element('',{contentDocument:menu})],'#frame2[name=mainFrame]':[element('',{contentDocument:data})]});
  return {root,data,menu,clicked,clientRows,dataMap};
}
test('authenticated physical firmware walks only the observed status and DHCP menu',()=>{
  const p=panel();
  assert.deepEqual(execute(p.root,[0]),{tipo:'passo',numero:81});
  assert.deepEqual(execute(p.root,[81]),{tipo:'passo',numero:82});
  assert.deepEqual(execute(p.root,[82]),{tipo:'passo',numero:83});
  p.data.body=element('Lista de Clientes DHCP');
  const x=execute(p.root,[83]);
  assert.equal(x.tipo,'tplink_lista');assert.equal(x.identidadeConfirmada,true);
  assert.deepEqual(x.clientes.map(v=>[v.nome,v.ip,v.regra]),[['Celular de teste','192.168.1.110',-2],['Notebook de teste','192.168.1.111',-2]]);
  assert.equal(x.parcial,true);assert.ok(x.clientes.every(v=>!('mac' in v)));
  assert.deepEqual(p.clicked,['#menu_status','#menu_dhcp','#menu_dhcpclient']);
});
test('different firmware stops instead of opening DHCP',()=>{const p=panel('0.9.1 unknown');assert.equal(execute(p.root,[81]).tipo,'incompativel');assert.equal(p.clicked.length,0)});
test('foreign frame cannot expose clients',()=>{const p=panel();p.data.location={...loc('/mainFrame.htm'),origin:'http://other.invalid'};assert.equal(execute(p.root,[83]).tipo,'aguarde')});
test('write request cannot reach client list or vendor controls',()=>{const p=panel();assert.equal(execute(p.root,[83,{write:true}]).tipo,'incompativel');assert.equal(p.clicked.length,0)});
test('duplicate client identities silently excluded from actionable inventory',()=>{const p=panel();p.data.body=element('Lista de Clientes DHCP');p.clientRows.push(row(['3','Duplicate','02:00:00:00:00:01','192.168.1.199','0']));assert.equal(execute(p.root,[83]).clientes.length,1)});
test('wrong column mapping never renders misleading devices',()=>{const p=panel();p.data.body=element('Lista de Clientes DHCP');p.dataMap.tr=[row([...headers].reverse()),...p.clientRows];assert.equal(execute(p.root,[83]).tipo,'incompativel')});
function login(){
 const u=element('',{value:''}),pw=element('',{value:''}),btn=element(),clicks=[];
 const label=element('Login',{parentElement:btn,click:()=>clicks.push('original')});
 const map={'#mnum':[element('Número do Modelo TL-WR840N')],'#mname':[element('Roteador Wireless N 300Mbps')],
 'input#userName[type=text]':[u],'input#pcPassword[type=password]':[pw],'label#loginBtn':[btn],'span#loginBtnText':[label],
 'input:not([type=hidden]),select,textarea':[u,pw]};
 const root=doc('/',map);return {root,u,pw,map,clicks};
}
test('login probe never reads or fills credential fields',()=>{const l=login();assert.equal(execute(l.root,[0,null,null,0,{mode:'probe'}]).tipo,'login_nativo');assert.equal(l.u.value,'');assert.equal(l.pw.value,'');assert.equal(l.clicks.length,0)});
test('explicit native submission only uses original button and fake test credentials',()=>{const l=login();const x=execute(l.root,[0,null,null,0,{mode:'native',usuario:'fixture',senha:'fixture-test'}]);assert.equal(x.tipo,'login_enviado');assert.equal(l.u.value,'fixture');assert.equal(l.pw.value,'fixture-test');assert.deepEqual(l.clicks,['original'])});
test('automatic submission or extra visible fields fail before any credentials are entered',()=>{const l=login();assert.equal(execute(l.root,[0,null,null,0,{mode:'submit',auto:true,usuario:'fixture',senha:'fixture-test'}]).tipo,'login_inseguro');l.map['input:not([type=hidden]),select,textarea'].push(element());assert.equal(execute(l.root,[0,null,null,0,{mode:'native',usuario:'fixture',senha:'fixture-test'}]).tipo,'login_inseguro');assert.equal(l.clicks.length,0);assert.equal(l.u.value,'')});

function checkRow(values,id){return {cells:[element('',{querySelector:()=>({id})}),...values.map(v=>element(v))]}}
function inspectAcl({wireless=false,pager=false,enabled=true,duplicate=false,deny=false,empty=false,truncated=false,badLink=false}={}) {
  const p=panel(), links={}, d=p.dataMap;
  p.menu.querySelectorAll=id=>links[id]||[];
  const hrefs={'#menu_dhcp':'#__dhcp.htm','#menu_dhcpclient':'#__dhcpClient.htm','#menu_fw':'#__fwRules.htm','#menu_fwlan':'#__fwLan.htm','#menu_fwrule':'#__fwRules.htm'};
  if(wireless) Object.assign(hrefs,{'#menu_wl':'#__wlBasic.htm','#menu_wlstat':'#__wlStats.htm'});
  if(pager) d['[aria-current="page"],[role="status"],.pagination,.pager']=[element('Página 1 de 2')];
  for(const id of Object.keys(hrefs))
    links[id]=[{tagName:'A',getAttribute:()=>badLink&&id==='#menu_fw'?'#__other.htm':hrefs[id],click:()=>p.clicked.push(id)}];
  const run=vm.runInNewContext(script,{document:p.root,location:p.root.location,setTimeout(){}});
  const read=n=>run(n,null,null,null,null,'acl:fixture');
  assert.equal(read(81).numero,82);
  assert.equal(read(82).numero,83);
  p.data.body=element('Lista de Clientes DHCP');
  const open=read(83);
  if(badLink) {assert.equal(open.acl,'unknown');assert.ok(!p.clicked.includes('#menu_fw'));return open;}
  if(wireless){
    assert.equal(open.numero,87);assert.equal(read(87).numero,88);
    p.data.body=element('Estatísticas Wireless');
    d['#staTbl']=[{rows:[row(['ID','Endereço MAC','Status Atual:','Pacotes Recebidos','Pacotes Enviados','SSID']),
       ...p.clientRows.map((r,i)=>row([String(i+1),r.cells[2].innerText,'Associado','1','2','fixture']))]}];
    assert.equal(read(88).numero,84);
  }else assert.equal(open.numero,84);
  d['#enableFw']=[{type:'checkbox',checked:enabled}];
  d['#act_en']=[{type:'radio',checked:!deny}];
  d['#act_dis']=[{type:'radio',checked:deny}];
  const global=read(84);
  if(enabled&&deny) {assert.ok(!p.clicked.includes('#menu_fwlan'));return global;}
  assert.equal(global.numero,85);
  const hostName=wireless?'WL-020000000001':'fixture';
  const host=checkRow([hostName,'02-00-00-00-00-01','Editar'],'lanid1');
  const hostHeader=checkRow(['Descrição','Info sobre Endereço','Editar'],'selAll');
  d['#lantbl']=[{rows:empty?[]:[host,...duplicate?[host]:[]]}];
  d.tr=[hostHeader,...d['#lantbl'][0].rows];
  const result=read(85);
  if(duplicate) return result;
  assert.equal(result.tipo,'aguarde');
  assert.equal(read(85).numero,86);
  const ruleHeader=checkRow(['Descrição','Host LAN','Alvo','Horário','Regra','Status','Editar'],'selAll');
  d['#fwtbl']=[{rows:empty?[]:[checkRow([wireless?hostName:'rule',truncated?'fix...':hostName,'Qualquer Host','Qualquer Horário','Negar','Desabilitado','Editar'],'fwid1')]}];
  d.tr=[ruleHeader,...d['#fwtbl'][0].rows];
  assert.deepEqual(p.clicked.slice(-3),['#menu_fw','#menu_fwlan','#menu_fwrule']);
  return read(86);
}
test('ACL inspection reads separate header and checkbox body like official BR firmware',()=>{
  const r=inspectAcl();
  assert.equal(r.matches,1);assert.equal(r.acl,'allow');
  assert.ok(!JSON.stringify(r).includes('02:00:00'));
  assert.ok(r.clientes.every(c=>c.regra===-2));
});
test('duplicate or truncated host names never offer control',()=>{
  assert.equal(inspectAcl({duplicate:true}).acl,'unknown');
  assert.equal(inspectAcl({truncated:true}).acl,'unknown');
});
test('ACL off reads existing saved rules without enabling, while default-deny stays read-only',()=>{
  const off=inspectAcl({enabled:false});assert.equal(off.acl,'off');assert.equal(off.visibleRules,1);assert.equal(off.defaultAllow,true);
  const empty=inspectAcl({enabled:false,empty:true});assert.equal(empty.acl,'off');assert.equal(empty.visibleRules,0);
  const denied=inspectAcl({enabled:false,deny:true});assert.equal(denied.acl,'off');assert.equal(denied.defaultAllow,false);
  assert.equal(inspectAcl({deny:true}).acl,'deny');
});
test('empty host and rule inventories are recognized only with exact headers',()=>{
  const r=inspectAcl({empty:true});assert.equal(r.acl,'allow');assert.equal(r.matches,0);
});
test('unexpected menu link is never followed',()=>assert.equal(inspectAcl({badLink:true}).acl,'unknown'));
test('second documented TP-Link gateway is accepted only within one pinned origin',()=>{
  const p=panel();p.root.location={...p.root.location,origin:'http://192.168.0.1'};
  for(const frameSelectors of ['frame[name=topFrame],iframe[name=topFrame]','#frame1[name=bottomLeftFrame]','#frame2[name=mainFrame]']){
    const d=p.root.querySelectorAll(frameSelectors)[0].contentDocument;d.location={...d.location,origin:'http://192.168.0.1'};
  }
  assert.equal(execute(p.root,[0]).tipo,'passo');assert.equal(execute(p.root,[81]).numero,82);
  assert.equal(execute(p.root,[82]).numero,83);p.data.body=element('Lista de Clientes DHCP');assert.equal(execute(p.root,[83]).tipo,'tplink_lista');
  p.data.location={...p.data.location,origin:'http://192.168.1.1'};assert.equal(execute(p.root,[83]).tipo,'aguarde');
});

test('private gateway discovery does not require either factory-default IP',()=>{
  for(const origin of ['http://192.168.100.1','http://10.54.80.253','http://172.16.42.1']){
    const p=panel();p.root.location={...p.root.location,origin};
    for(const selector of ['frame[name=topFrame],iframe[name=topFrame]','#frame1[name=bottomLeftFrame]','#frame2[name=mainFrame]']){
      const d=p.root.querySelectorAll(selector)[0].contentDocument;d.location={...d.location,origin};
    }
    assert.equal(execute(p.root,[0]).tipo,'passo');assert.equal(execute(p.root,[81]).numero,82);
    assert.equal(execute(p.root,[82]).numero,83);p.data.body=element('Lista de Clientes DHCP');assert.equal(execute(p.root,[83]).tipo,'tplink_lista');
  }
});
test('public, malformed and alternate-port origins are not accepted by TP-Link adapter',()=>{
  for(const origin of ['http://8.8.8.8','http://192.168.1.1.evil.invalid','http://192.168.1.1:8080','http://010.0.0.1','https://192.168.0.1','http://172.32.0.1']){
    const p=panel();p.root.location={...p.root.location,origin};assert.equal(execute(p.root,[0]),null);
  }
});

function inspectWireless({tip,filter,prepareFilter,loadFilter,report=false,badHeader=false,duplicate=false,wrongLink=false,missing=false,plain=false}={}) {
  const p=panel(), links={}, d=p.dataMap;
  const hrefs={'#menu_dhcp':'#__dhcp.htm','#menu_dhcpclient':'#__dhcpClient.htm','#menu_wl':'#__wlBasic.htm','#menu_wlstat':'#__wlStats.htm','#menu_fw':'#__fwRules.htm'};
  for(const [id,href] of Object.entries(hrefs)) links[id]=[{tagName:'A',getAttribute:()=>wrongLink&&id==='#menu_wlstat'?'#__other.htm':href,click:()=>p.clicked.push(id)}];
  p.menu.querySelectorAll=id=>links[id]||[];
  const run=vm.runInNewContext(script,{document:p.root,location:p.root.location,setTimeout(){}});
  const read=n=>run(n,null,null,null,null,plain?'wireless-fixture':'acl:wireless-fixture');
  assert.equal(read(81).numero,82);assert.equal(read(82).numero,83);
  p.data.body=element('Lista de Clientes DHCP');assert.equal(read(83).numero,87);
  const nav=read(87);
  if(wrongLink) {assert.equal(nav.numero,84);assert.ok(!p.clicked.includes('#menu_wlstat'));}
  else {
    assert.equal(nav.numero,88);
    p.data.body=element('Estatísticas Wireless');
    const hdr=['ID','Endereço MAC','Status Atual:','Pacotes Recebidos','Pacotes Enviados','SSID'];
    const associated=row(['1','02:00:00:00:00:01','Associado','15','8','Simulated']);
    d['#staTbl']=[{rows:[row(badHeader?hdr.slice().reverse():hdr),...missing?[]:[associated,...duplicate?[associated]:[],row(['3','02:00:00:00:00:03','Associado','1','1','Simulated'])]]}];
    if(tip!==undefined)d['#tip']=[element(tip)];
    if(filter)links['#menu_wlacl']=[{tagName:'A',getAttribute:()=>filter==='wrong'?'#__other.htm':'#__wlAcl.htm',click:()=>p.clicked.push('filter')}];
    prepareFilter?.(p.data.defaultView);
    let r=read(88);
    if(r.tipo==='aguarde'){
      p.root[Symbol.for('wfl.wr840n.inspection')].start=0;
      r=read(88);
    }
    if(filter && filter!=='wrong'){
      assert.equal(r.numero,89);
      assert.equal(read(89).tipo,'aguarde');
      const control=(tagName,show,extra)=>element('',{tagName,getClientRects:()=>show?[{}]:[],
        classList:{contains:c=>c==='nd'&&!show},click(){throw Error('write')},...extra});
      const active=filter==='on'||filter==='allow';
      d['#acl_enabled']=[control('SPAN',active)];
      d['#acl_disabled']=[control('SPAN',!active||filter==='both')];
      d['#acl_en']=[control('INPUT',!active,{type:filter==='legacy'?'radio':'button'})];
      d['#acl_dis']=[control('INPUT',active||filter==='both',{type:'button'})];
      d['#deny']=[control('INPUT',true,{type:'radio',name:'rule',checked:filter!=='allow'})];
      d['#allow']=[control('INPUT',true,{type:'radio',name:'rule',checked:filter==='allow'||filter==='ambiguous'})];
      d['#macTbl']=[{rows:[{cells:[{tagName:'TH'}]},{cells:[{tagName:'TD'},{tagName:'TD'}]}]}];
      if(['ambiguous','both','legacy'].includes(filter))p.root[Symbol.for('wfl.wr840n.inspection')].start=0;
      loadFilter?.(p.data.defaultView,d['#macTbl'][0]);
      r=read(89);
      if(r.tipo==='aguarde')r=read(89);
    }
    if(plain){assert.equal(r.tipo,'tplink_lista');assert.ok(!p.clicked.includes('#menu_fw'));assert.deepEqual(JSON.stringify(read(88)),JSON.stringify(r));return r.clientes;}
    assert.equal(r.numero,84);
  }
  d['#enableFw']=[{type:'checkbox',checked:false}];d['#act_en']=[{type:'radio',checked:true}];d['#act_dis']=[{type:'radio',checked:false}];
  // This fixture does not expose the host menu. Inventory evidence remains partial.
  const result=read(84);
  assert.equal(result.tipo,'aguarde'); 
  const navState=p.root[Symbol.for('wfl.wr840n.inspection')]; 
  navState.start=0;
  const finished=read(84);
  assert.equal(finished.acl,'unknown');assert.equal(finished.parcial,true);
  assert.ok(!JSON.stringify(finished).includes('02:00:00'));
  return report?JSON.parse(JSON.stringify(finished.evidence)):finished.clientes;
}
test('wireless association includes matching leases and unknown stations without inventing an IP',()=>{
  const clients=inspectWireless();assert.equal(clients.length,3);
  assert.deepEqual(Array.from(clients,c=>c.rede),['Wi-Fi · associado','DHCP · presença não confirmada','Wi-Fi · associado']);
  assert.equal(clients[2].nome,'Desconhecido');assert.equal(clients[2].ip,'');
  assert.ok(clients.every(c=>c.regra===-2));
});
test('empty, malformed, duplicate or unexpected wireless evidence never implies offline or online',()=>{
  for(const opt of [{badHeader:true},{duplicate:true},{wrongLink:true},{missing:true}])
    assert.ok(inspectWireless(opt).every(c=>c.rede==='DHCP · presença não confirmada'));
});

test('ordinary device refresh reads wireless presence without visiting access control',()=>{
  const clients=inspectWireless({plain:true});assert.deepEqual(Array.from(clients,c=>c.rede),['Wi-Fi · associado','DHCP · presença não confirmada','Wi-Fi · associado']);
});

test('router placeholder Unknown is displayed in Portuguese',()=>{const p=panel();p.clientRows[0].cells[1].innerText='Unknown';p.data.body=element('Lista de Clientes DHCP');assert.equal(execute(p.root,[83]).clientes[0].nome,'Desconhecido');});


test('empty same-origin top frame waits instead of marking the router incompatible',()=>{
 const p=panel(); const top=p.root.querySelectorAll('frame[name=topFrame],iframe[name=topFrame]')[0].contentDocument;
 top.body=element(''); assert.equal(execute(p.root,[0]).tipo,'aguarde'); assert.equal(p.clicked.length,0);
 top.body=element('Roteador Wireless N 300Mbps Número do Modelo TL-WR840N'); assert.equal(execute(p.root,[0]).numero,81);
});
test('partially loaded status waits; complete mismatched firmware remains incompatible',()=>{
 const p=panel(); p.data.body=element('Status Versão de Firmware: '+firmware);
 assert.equal(execute(p.root,[81]).tipo,'aguarde'); assert.equal(p.clicked.length,0);
 p.data.body=element('Versão de Firmware: other Versão de Hardware: TL-WR840N v6 00000006 Modo de Operação: Roteador');
 assert.deepEqual(execute(p.root,[81]),{tipo:'incompativel',motivo:'TP_FIRMWARE'});assert.equal(p.clicked.length,0);
});
test('missing status menu waits; incorrect status link is refused',()=>{
 const p=panel(); const old=p.menu.querySelectorAll; p.menu.querySelectorAll=key=>key==='#menu_status'?[]:old(key);
 assert.equal(execute(p.root,[0]).tipo,'aguarde'); assert.equal(p.clicked.length,0);
 p.menu.querySelectorAll=key=>key==='#menu_status'?[element('',{tagName:'A',getAttribute:()=> '#__unknown.htm'})]:old(key);
 assert.deepEqual(execute(p.root,[0]),{tipo:'incompativel',motivo:'TP_STATUS_LINK'});
});

test('native preflight correlates DHCP/WLAN/host/rule without returning identifiers or ownership',()=>{
 const report=inspectAcl({wireless:true,pager:true});
 assert.equal(report.evidence.associated,2);
 assert.equal(report.evidence.uniqueLeases,true);
 assert.equal(report.evidence.candidateCount,1);
 assert.deepEqual(Array.from(report.evidence.candidates),[true,false]);
 for(const key of ['dhcp','wlan','hosts','rules'])assert.equal(report.evidence[key].pages,2);
 assert.equal(report.parcial,true);
 assert.ok(report.clientes.every(c=>c.regra===-2));
 assert.doesNotMatch(JSON.stringify(report.evidence),/WL-|02:00|192\.|fixture|ownershipConfirmed|directionVerified/);
});
test('ACL off with zero visible rows and no pager supplies no proof of completeness',()=>{
 const report=inspectAcl({enabled:false,empty:true,wireless:true});
 assert.equal(report.evidence.visibleHosts,0);
 assert.equal(report.evidence.rules.pages,0);
 assert.equal(report.evidence.rules.total,-1);
 assert.equal(report.evidence.candidateCount,0);
 assert.equal(report.parcial,true);
});

// Same document and menu, two explicit inspections. No clocks or real network.
function repeatedPanel(){
 const p=panel(),d=p.dataMap,old=p.menu.querySelectorAll,status=p.data.body,expiry=[];
 let now=1000,expanded=false;
 const links={};
 for(const [id,href] of Object.entries({'#menu_fw':'#__fwRules.htm','#menu_fwlan':'#__fwLan.htm','#menu_fwrule':'#__fwRules.htm'})){
   links[id]=element('',{tagName:'A',getAttribute:()=>href,
     getClientRects:()=>id==='#menu_fw'||expanded?[{}]:[],
     click:()=>{p.clicked.push(id);if(id==='#menu_fw')expanded=!expanded;}});
 }
 p.menu.querySelectorAll=id=>links[id]?[links[id]]:old(id);
 const run=vm.runInNewContext(script,{document:p.root,location:p.root.location,Date:{now:()=>now},setTimeout:fn=>expiry.push(fn)});
 const read=(step,n=1)=>run(step,null,null,null,null,'acl:fixture-'+n,n);
 function start(n){
   p.data.body=status;d.tr=[header,...p.clientRows];
   assert.equal(read(10,n).numero,81);assert.equal(read(81,n).numero,82);
   assert.equal(read(82,n).numero,83);
   p.data.body=element('Lista de Clientes DHCP');
   assert.equal(read(83,n).numero,84);
 }
 function policy(){
   d['#enableFw']=[{type:'checkbox',checked:false}];
   d['#act_en']=[{type:'radio',checked:true}];
   d['#act_dis']=[{type:'radio',checked:false}];
 }
 function hosts(){d['#lantbl']=[{rows:[]}];d.tr=[checkRow(['Descrição','Info sobre Endereço','Editar'],'selAll')];}
 function rules(){d['#fwtbl']=[{rows:[]}];d.tr=[checkRow(['Descrição','Host LAN','Alvo','Horário','Regra','Status','Editar'],'selAll')];}
 return {p,d,read,start,policy,hosts,rules,expiry,advance:ms=>now+=ms};
}
test('repeat preflight uses expanded submenu and rejects stale evaluations and expiry callbacks',()=>{
 const f=repeatedPanel();
 for(const n of [1,2]){
   f.start(n);
   if(n===2){
     const clicks=f.p.clicked.length;
     f.expiry[0]();
     for(const old of [10,81,84,85,86])assert.equal(f.read(old,1).motivo,'TP_SCAN_STATE');
     assert.equal(f.p.clicked.length,clicks);
   }
   f.policy();assert.equal(f.read(84,n).numero,85);
   f.hosts();assert.equal(f.read(85,n).tipo,'aguarde');assert.equal(f.read(85,n).numero,86);
   f.rules();
   for(let i=0;i<3;i++){
     const r=f.read(86,n);assert.equal(r.acl,'off');assert.equal(r.visibleRules,0);
     assert.equal(r.evidence.stage,86);assert.equal(r.evidence.rules.pages,0);
   }
 }
 assert.deepEqual(f.p.clicked.filter(k=>k.startsWith('#menu_fw')),
  ['#menu_fw','#menu_fwlan','#menu_fwrule','#menu_fwrule','#menu_fwlan','#menu_fwrule']);
});
test('slow ACL, late hosts header and changing body wait without accepting stale rules',()=>{
 const f=repeatedPanel();f.start(1);
 f.advance(3800);assert.equal(f.read(84).tipo,'aguarde');
 f.policy();assert.equal(f.read(84).numero,85);
 f.p.data.readyState='loading';f.advance(3600);assert.equal(f.read(85).tipo,'aguarde');
 f.p.data.readyState='complete';f.hosts();f.d.tr=[];
 assert.equal(f.read(85).tipo,'aguarde');f.hosts();
 assert.equal(f.read(85).tipo,'aguarde');
 f.d['#lantbl'][0].rows.push(checkRow(['fixture','02-00-00-00-00-01','Editar'],'lanid1'));
 assert.equal(f.read(85).tipo,'aguarde');assert.equal(f.read(85).numero,86);
 f.advance(4200);assert.equal(f.read(86).tipo,'aguarde');
 f.rules();assert.equal(f.read(86).evidence.visibleHosts,1);
});
test('missing host page on retry never inherits previous evidence',()=>{
 const f=repeatedPanel();f.start(1);f.policy();f.read(84);f.hosts();f.read(85);f.read(85);f.rules();
 assert.equal(f.read(86).evidence.visibleHosts,0);
 f.start(2);f.read(84,2);delete f.d['#lantbl'];f.advance(5100);
 const r=f.read(85,2);assert.equal(r.acl,'unknown');assert.equal(r.visibleRules,-1);
 assert.equal(r.evidence.stop,'TP_HOST_TABLE_WAIT');assert.equal(r.evidence.hosts,undefined);
 assert.equal(r.evidence.rules,undefined);assert.equal(r.evidence.visibleHosts,-1);
});
test('legacy navigation controls are counted without click, text or completeness inference',()=>{
 const f=repeatedPanel();let clicks=0;
 f.d['input[type="button"],button,a[rel="prev"],a[rel="next"]']=
  ['Anterior','Próxima','private-marker'].map(value=>element('',{value,tagName:'INPUT',disabled:true,click:()=>clicks++}));
 f.start(1);f.policy();f.read(84);f.hosts();f.read(85);f.read(85);f.rules();
 const report=f.read(86);
 for(const key of ['dhcp','hosts','rules']){
   const page=report.evidence[key];
   assert.deepEqual([page.prevCount,page.nextCount,page.disabled,page.pages,page.total],[1,1,2,0,-1]);
 }
 assert.equal(clicks,0);assert.equal(report.parcial,true);
 assert.doesNotMatch(JSON.stringify(report.evidence),/private-marker|Anterior|Próxima/);
});

test('missing ACL parent has bounded wait even when the DHCP table is re-read',()=>{
 const f=repeatedPanel(),lookup=f.p.menu.querySelectorAll;
 f.p.menu.querySelectorAll=id=>id==='#menu_fw'?[]:lookup(id);
 assert.equal(f.read(10).numero,81);assert.equal(f.read(81).numero,82);assert.equal(f.read(82).numero,83);
 f.p.data.body=element('Lista de Clientes DHCP');
 assert.equal(f.read(83).tipo,'aguarde');f.advance(3500);assert.equal(f.read(83).tipo,'aguarde');
 f.advance(1600);assert.equal(f.read(83).evidence.stop,'TP_ACL_MENU_WAIT');
});
test('opening rules after menu expansion happens once even when policy is slow',()=>{
 const f=repeatedPanel();f.start(1);
 f.advance(800);assert.equal(f.read(84).tipo,'aguarde');
 f.advance(3400);assert.equal(f.read(84).tipo,'aguarde');
 assert.equal(f.p.clicked.filter(x=>x==='#menu_fwrule').length,1);
 f.policy();assert.equal(f.read(84).numero,85);
 f.hosts();f.read(85);assert.equal(f.read(85).numero,86);
 f.advance(5100);const r=f.read(86);
 assert.equal(r.evidence.stop,'TP_RULE_TABLE_WAIT');
 assert.equal(r.visibleRules,-1);assert.equal(r.evidence.visibleHosts,0);
});

function structuralReport(attrs={},caption=''){
 const f=repeatedPanel();f.start(1);f.policy();f.read(84);f.hosts();f.read(85);f.read(85);f.rules();
 const table=f.d['#fwtbl'][0];
 table.caption=element(caption);
 table.getAttribute=key=>attrs[key]??null;
 Object.defineProperty(table,'innerHTML',{get(){throw Error('HTML must not be collected');}});
 return f.read(86);
}
test('structural metadata distinguishes absent, declared zero, capacity and additional pages',()=>{
 const absent=structuralReport();
 assert.equal(absent.evidence.dhcp.rows,2);
 assert.equal(absent.evidence.hosts.rows,0);
 assert.equal(absent.evidence.hosts.filtered,true);
 assert.equal(absent.evidence.rules.filtered,true);
 assert.equal(absent.evidence.rules.rows,0);
 assert.equal(absent.evidence.rules.shape,'absent');
 const capacity=structuralReport({'data-max-entries':'32'});
 assert.equal(capacity.evidence.rules.capacity,32);
 assert.equal(capacity.evidence.rules.declared,undefined);
 assert.equal(capacity.evidence.rules.shape,'hint');
 const zero=structuralReport({},'Total de entradas: 0');
 assert.equal(zero.evidence.rules.declared,0);
 const more=structuralReport({'data-page-size':'8','data-total-count':'10'},'Página 1 de 2');
 assert.equal(more.evidence.rules.shape,'partial');
 assert.equal(more.evidence.rules.pageCount,2);
 assert.equal(more.evidence.rules.size,8);
 for(const r of [absent,capacity,zero,more]){
   assert.equal(r.parcial,true);assert.equal(r.evidence.rules.pages,0);
   assert.equal(r.evidence.rules.total,-1);assert.equal(r.evidence.allPagesVerified,undefined);
 }
});
test('structural metadata rejects conflicting, malformed or identifying values without logging them',()=>{
 for(const attrs of [{'data-total':'4','data-total-count':'5'},{'data-total':'20000'},
  {'data-page':'2','data-total-pages':'1'},{'data-total':'20','data-max-entries':'8'},
  {'data-page-size':'private-marker'},{'data-total':'192.0.2.5'},{'data-page':'0'}]){
   const r=structuralReport(attrs,'private-marker 1234');
   assert.equal(r.evidence.rules.shape,'conflict');
   assert.doesNotMatch(JSON.stringify(r.evidence),/private-marker|192\.0\.2\.5|1234|20000/);
   assert.equal(r.parcial,true);
 }
});

test('BR station counter is independent of pagination and DHCP',()=>{
  const ok=inspectWireless({tip:'Total de estações: 2',report:true});
  assert.equal(ok.wlan.stations,2);assert.equal(ok.wlan.rows,2);
  assert.equal(ok.wlan.pages,0);assert.equal(ok.wlan.total,-1);
  assert.equal(ok.dhcp.stations,undefined);
  for(const tip of ['3','0']){
    const bad=inspectWireless({tip,report:true});
    assert.equal(bad.wlan.stations,Number(tip));assert.equal(bad.associated,-1);
  }
  for(const tip of ['2 / 3','999','02','00:11:22','192.0.2.1','']){
    const r=inspectWireless({tip,report:true});
    assert.equal(r.wlan.stations,undefined);
  }
  assert.equal(inspectWireless({tip:'0',missing:true,report:true}).wlan.stations,0);
});
test('Wi-Fi MAC filter selection is structural only and never implies allow or deny',()=>{
  for(const filter of ['on','off','allow','ambiguous','both','legacy','wrong']){
    const e=inspectWireless({tip:'2',filter,report:true});
    if(['on','off','allow'].includes(filter))assert.deepEqual(e.wifiFilter,
        {selection:filter==='off'?'disabled':'enabled',policy:filter==='allow'?'allow':'deny',tableRows:2,rows:1});
    else assert.equal(e.wifiFilter,undefined);
    assert.equal(e.associated,2);assert.equal(e.allPagesVerified,undefined);
  }
});
test('firmware suffix and conflicting versions reject discovery',()=>{
  for(const build of [firmware+'x',firmware+' Versão de Firmware: unknown']){
    const p=panel(build);assert.equal(execute(p.root,[81]).tipo,'incompativel');
    assert.deepEqual(p.clicked,[]);
  }
});

test('passive filter reads only dense loaded lists; labels are local hints, not authorization',()=>{
  const inspect=(loadFilter,prepareFilter)=>inspectWireless({tip:'2',filter:'on',report:true,loadFilter,prepareFilter}).wifiFilter;
  const item={get MAC(){throw Error('entry read');}};
  const present=inspect(w=>{
    w.wlanFilterList=[item];
    w.wlanObj={name:'Simulated',__stack:'private-stack'};
  });
  assert.deepEqual(present,{selection:'enabled',policy:'deny',tableRows:2,rows:1,listCount:1,stationScope:'match'});
  const different=inspect(w=>{
    w.wlanFilterList=[];w.wlanObj={name:'other',__stack:'private-stack'};
  });
  assert.equal(different.stationScope,'different');
  assert.equal(different.rows,1);assert.equal(different.listCount,0);
  const empty=inspect((w,t)=>{w.wlanFilterList=[];t.rows.pop();});
  assert.equal(empty.rows,0);assert.equal(empty.listCount,0);
  assert.equal(empty.stationScope,undefined);
  for(const list of [null,{},[null],new Array(1),Array(513).fill(item)]){
    assert.equal(inspect(w=>{w.wlanFilterList=list;}).listCount,undefined);
  }
  assert.equal(inspect(null,w=>{w.wlanFilterList=[item];}).listCount,undefined);
  let calls=0;
  const unknown=inspect(w=>{
    Object.defineProperty(w,'wlanFilterList',{get(){calls++;return [item];}});
    w.wlanObj={get name(){calls++;return 'private';},__stack:'private-stack'};
  });
  assert.equal(calls,0);assert.equal(unknown.listCount,undefined);
  assert.equal(unknown.stationScope,undefined);
});
