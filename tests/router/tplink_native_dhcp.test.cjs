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

function inspectAcl({enabled=true,duplicate=false,deny=false}={}) {
  const p=panel(), links={}, d=p.dataMap;
  p.menu.querySelectorAll=id=>links[id]||[];
  for(const id of ['#menu_dhcp','#menu_dhcpclient','#menu_fw','#menu_fwlan','#menu_fwrule'])
    links[id]=[{tagName:'A',getAttribute:()=>id==='#menu_dhcp'?'#__dhcp.htm':id==='#menu_dhcpclient'?'#__dhcpClient.htm':'#fixture',click:()=>p.clicked.push(id)}];
  const run=vm.runInNewContext(script,{document:p.root,location:p.root.location,setTimeout(){}});
  const read=n=>run(n,null,null,null,null,'acl:fixture');
  assert.equal(read(81).numero,82);
  assert.equal(read(82).numero,83);
  p.data.body=element('Lista de Clientes DHCP');
  assert.equal(read(83).numero,84);
  assert.equal(read(84).numero,85);
  const host=row(['fixture','02-00-00-00-00-01','']);
  d['#lantbl']=[{rows:[row(['Descrição','Info sobre Endereço','Editar']),host,...duplicate?[host]:[]]}];
  const result=read(85);
  if(duplicate) return result;
  assert.equal(result.numero,86);
  d['#fwtbl']=[{rows:[row(['Descrição','Host LAN','Alvo','Horário','Regra','Status','Editar']),row(['rule','fixture','any','any','deny','off',''])]}];
  d['#enableFw']=[{type:'checkbox',checked:enabled}];
  d['#act_en']=[{type:'radio',checked:!deny}];
  d['#act_dis']=[{type:'radio',checked:deny}];
  assert.deepEqual(p.clicked.slice(-3),['#menu_fw','#menu_fwlan','#menu_fwrule']);
  return read(86);
}
test('ACL inspection joins exact host and lease without leaking MAC or claiming presence',()=>{
  const r=inspectAcl();
  assert.equal(r.matches,1);assert.equal(r.acl,'allow');
  assert.ok(!JSON.stringify(r).includes('02:00:00'));
  assert.ok(r.clientes.every(c=>c.regra===-2));
});
test('duplicate hosts and incompatible global settings never offer control',()=>{
  assert.equal(inspectAcl({duplicate:true}).acl,'unknown');
  assert.equal(inspectAcl({enabled:false}).acl,'off');
  assert.equal(inspectAcl({deny:true}).acl,'deny');
});
