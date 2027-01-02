const {test} = require('node:test');
const assert = require('node:assert/strict');
const {JSDOM} = require('jsdom');
const js = require('node:fs').readFileSync('app/src/staging/assets/router/zte_f670l.js','utf8');

function page(url='http://192.168.1.1/') {
  const w = new JSDOM('<footer id="page_footer">F670L V9.0.11P3N10</footer>',{url,runScripts:'outside-only'}).window;
  w.Element.prototype.getClientRects = function(){return this.closest('[hidden]') ? [] : [{}]};
  Object.defineProperty(w.HTMLElement.prototype,'innerText',{get(){return this.textContent}});
  w.document.title='F670L';
  const read = w.eval(js);
  return {doc:w.document, read, render(html){
    w.document.body.innerHTML = '<footer id="page_footer">F670L V9.0.11P3N10</footer><h1 id="ParentCtrlBar"></h1><div id="ParentCtrl_container">'+html+'</div>';
    return read(0);
  }};
}
function row(n,name,a,b){
  return '<div id="topLine_ParentCtrl:'+n+'"><span id="instName_ParentCtrl:'+n+'">'+name+'</span>'+
    [a,b].map((v,i)=>v==null?'':'<input type="radio" id="Enable'+(1-i)+':ParentCtrl:'+n+'" '+(v?'checked':'')+'>').join('')+'</div>';
}
test('inclusão, renomeação, reordenação e exclusão',()=>{
  const {render}=page();
  const a=row(42,'A',true,false), b=row(5,'B',false,true);
  assert.equal(render(a).regras[0].estado,'ligado');
  assert.equal(render(a+b).regras[1].estado,'desligado');
  assert.equal(render(b+row(42,'C',true,false)).regras[1].nome,'C');
  assert.equal(render(b).regras.length,1);
});
test('não inclui clientes Wi-Fi ou moldes ocultos',()=>{
  assert.equal(page().render('<div>Cliente online</div><div hidden>'+row(3,'Z',true,false)+'</div>'+row(8,'Y',false,true)).regras.length,1);
});
test('estados ausentes ou contraditórios',()=>{
  for (const pair of [[true,true],[false,false],[null,true],[false,null],[null,null]])
    assert.equal(page().render(row(1,'A',...pair)).regras[0].estado,'incerto');
});
test('identificadores ambíguos e nomes ausentes',()=>{
  const {render}=page();
  for(const html of [row(2,'A')+row(2,'B'),row('x','A'),row(3,''),row(1,'A').replace('instName_ParentCtrl:1','instName_ParentCtrl:2')])
    assert.equal(render(html).tipo,'ambiguo');
});
test('nomes repetidos não mesclam linhas',()=>{
  const r=page().render(row(8,'A',false,true)+row(9,'A',true,false)).regras;
  assert.equal(r.length,2);
  assert.ok(r.every(x=>x.duplicada));
});
test('lista vazia e painel incompleto',()=>{
  assert.equal(page().render('').tipo,'aguarde');
  assert.equal(page().render('Criar Novo Item').regras.length,0);
});
test('login sem ler valor e bloqueio de outra origem',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<input type="password">';
  Object.defineProperty(doc.querySelector('input'),'value',{get(){throw Error('acesso proibido')}});
  assert.equal(read(0).tipo,'login');
  assert.equal(page('http://192.168.1.1.example/').read(0).tipo,'bloqueado');
});
test('navegação oficial sem clicar em aplicar',()=>{
  const {doc,read}=page();
  doc.body.insertAdjacentHTML('beforeend','<div id="LogOffLnk"></div><button aria-label="Abrir Menu"></button><a id="internet" hidden></a><a id="parentCtrl" hidden></a><button id="apply"></button>');
  let hits=[];
  doc.addEventListener('click',e=>{hits.push(e.target.id);e.target.nextElementSibling.hidden=false});
  for(let i=0;i<3;i++) assert.equal(read(i).numero,i+1);
  read(3);
  assert.deepEqual(hits,['','internet','parentCtrl']);
});
test('a atualização ignora cards antigos até sair e voltar pelo menu',()=>{
  const {doc,read,render}=page();
  render(row(1,'Antiga',false,true));
  doc.body.insertAdjacentHTML('afterbegin','<button id="LogOffLnk"></button><button aria-label="Abrir Menu"></button><a id="homePage" hidden></a>');
  const home=doc.querySelector('#homePage');
  doc.querySelector('[aria-label]').onclick=()=>home.hidden=false;
  let clicks=0;
  home.onclick=()=>clicks++;
  assert.equal(read(-3).numero,-2);
  assert.equal(read(-2).numero,-1);
  assert.equal(clicks,1);
  assert.equal(read(-1).tipo,'aguarde');
  doc.getElementById('ParentCtrl_container').remove();
  doc.body.append('Dispositivos WLAN');
  assert.equal(read(-1).numero,0);
});
test('login durante atualização e transição com sinais conflitantes',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<input type="password"><button id="LogOffLnk"></button>';
  assert.equal(read(-3).tipo,'aguarde');
  doc.querySelector('button').remove();
  assert.equal(read(-3).tipo,'login');
});
test('classifica a ação individual sem interpretar filtro como bloqueio',()=>{
  const {render}=page();
  const mode=(id,t)=>'<select hidden id="FilterMode:'+id+'"><option selected>'+t+'</option></select>';
  const html=[0,1,2,3,4].map(i=>row(i,'Nome '+i,true,false)).join('')+
    mode(2,'URL Lista Branca')+mode(1,'URL Lista Negra')+mode(0,'Banir Acesso à Internet')+
    mode(4,'Banir Acesso à Internet')+mode(4,'URL Lista Negra');
  assert.deepEqual(Array.from(render(html).regras,r=>r.tipo),['internet','sites','sites','desconhecido','desconhecido']);
});
test('campo de senha secundário não invalida painel autenticado',()=>{
  const {render}=page();
  assert.equal(render(row(1,'Exemplo',false,true)+'<input type="password">').tipo,'lista');
});
test('menu móvel pode ocultar Sair sem expirar durante atualização',()=>{
  const {doc,read}=page();
  doc.body.insertAdjacentHTML('beforeend','<button id="LogOffLnk" hidden></button><a id="homePage"></a>');
  assert.equal(read(-3).numero,-1);
});

const editorMode = id => '<select hidden id="FilterMode:'+id+'"><option selected>Banir Acesso à Internet</option></select>';
const editorRequest = {nome:'Alvo',tipo:'internet',esperado:'desligado'};
function editorPage(html,url) {
  const f = page(url);
  f.render(html);
  f.doc.body.insertAdjacentHTML('afterbegin','<button id="LogOffLnk" hidden></button>');
  return f;
}
test('nome e estado sem vínculo nunca autorizam edição',()=>{
  const {doc,read} = editorPage(row(2,'Outro',false,true) + row(9,'Alvo',false,true) +
    editorMode(9) + '<button id="apply">Aplicar</button>');
  const clicks = [];
  doc.addEventListener('click',e=>clicks.push(e.target.id));
  assert.equal(read(0,editorRequest).tipo,'mudou');
  assert.deepEqual(clicks,[]);
  assert.equal(doc.getElementById('Enable0:ParentCtrl:9').checked,true);
});
test('não abre edição se regra sumir, duplicar, trocar estado ou perder ação',()=>{
  for (const html of [
    row(9,'Outro',false,true)+editorMode(9),
    row(9,'Alvo',false,true)+row(10,'Alvo',false,true)+editorMode(9),
    row(9,'Alvo',true,false)+editorMode(9),
    row(9,'Alvo',false,true)
  ]) {
    const {doc,read}=editorPage(html);
    doc.addEventListener('click',()=> assert.fail('clique inesperado'));
    assert.equal(read(0,editorRequest).tipo,'mudou');
  }
});
test('edição exige sessão autenticada',()=>{
  const {read,render}=page();
  render(row(9,'Alvo',false,true)+editorMode(9));
  assert.equal(read(0,editorRequest).tipo,'mudou');
});
function form(n,name,unit,on=false){
  const line=row(n,name,on,!on).replaceAll('type="radio"','type="radio" name="pair'+n+'"');
  const id=k=>k+':'+n;
  const parts=['02','00','00','00','00',unit].map((v,j)=>
    '<input id="'+id('sub_ChildId'+j)+'" value="'+v+'">').join('');
  const days=['EveryDay','Time_Day_Su','Time_Day_M','Time_Day_T','Time_Day_We',
    'Time_Day_Th','Time_Day_Fri','Time_Day_Sa'].map(k=>'<input type="checkbox" id="'+id(k)+'" checked>').join('');
  const time=['StartHour','StartMin','EndHour','EndMin'].map(k=>
    '<select id="'+id(k)+'"><option>01</option><option>02</option></select>').join('');
  return '<div class="form_content">'+line+'<div id="changeArea_MACFilter:'+n+'">'+
    '<input id="Name:ParentCtrl:'+n+'" value="'+name+'">'+parts+days+time+editorMode(n)+
    '<input type="button" value="Aplicar" id="Btn_apply_ParentCtrl:'+n+'"></div></div>';
}
function fixture(){
  const f=page(), saves=[];
  const show=html=>{
    f.render(html);
    f.doc.body.insertAdjacentHTML('afterbegin','<button id="LogOffLnk">Sair</button>');
    return f.read(0).regras;
  };
  f.doc.addEventListener('click',e=>{if(e.target.value==='Aplicar')saves.push(e.target.id)});
  const [r]=show(form(1,'Alvo','01')+form(2,'Outra','02'));
  assert.ok(r.ref);
  return {...f,show,saves,req:{ref:r.ref,esperado:'desligado',fase:'aplicar'}};
}
test('reordenação e novo índice mantêm identidade, somente um Aplicar e releitura nos dois sentidos',()=>{
  const {doc,read,show,saves,req}=fixture();
  const html=form(1,'Outra','02')+form(8,'Alvo','01');
  const rows=show(html);
  assert.equal(rows[1].ref,req.ref);
  assert.equal(read(0,{...req,fase:'abrir'}).tipo,'aberto');
  assert.equal(read(0,req).tipo,'enviado');
  assert.equal(read(0,req).tipo,'mudou');
  assert.deepEqual(saves,['Btn_apply_ParentCtrl:8']);
  const after=show(form(3,'Alvo','01',true)+form(2,'Outra','02'));
  assert.equal(after[0].ref,req.ref);
  assert.equal(after[0].estado,'ligado');
  assert.equal(read(0,{...req,esperado:'ligado'}).tipo,'enviado');
  assert.deepEqual(saves,['Btn_apply_ParentCtrl:8','Btn_apply_ParentCtrl:3']);
  assert.equal(show(html)[1].estado,'desligado');
  assert.ok(!JSON.stringify(read(0)).includes('020000000001'));
});
test('identidade exata impede escrita para modelos ou firmwares parecidos',()=>{
  const variants=['F670L V9.0.11P3N100','F670L V9.0.11P3N10-beta',
    'F670L-PLUS V9.0.11P3N10','XF670L V9.0.11P3N10',
    'F670LЖ V9.0.11P3N10','F670L V9.0.11P3N10 V9.0.11P3N11',
    'F670L F670L2 V9.0.11P3N10'];
  for(const identity of variants){
    const f=fixture();
    f.doc.getElementById('page_footer').textContent=identity;
    assert.equal(f.read(0,f.req).tipo,'incompativel',identity);
    assert.deepEqual(f.saves,[]);
    f.doc.defaultView.close();
  }
  const f=fixture();
  f.doc.getElementById('page_footer').insertAdjacentHTML('afterend','<footer id="page_footer">F670L V9.0.11P3N10</footer>');
  assert.equal(f.read(0,f.req).tipo,'incompativel');
  assert.deepEqual(f.saves,[]);
  f.doc.defaultView.close();
});
test('lista nativa só confirma identidade com marcador de sessão único',()=>{
  const f=fixture();
  f.doc.getElementById('page_footer').textContent='Produto: ZXHN F670L | Software: V9.0.11P3N10';
  assert.equal(f.read(0).identidadeConfirmada,true);
  f.doc.getElementById('LogOffLnk').insertAdjacentHTML('afterend','<button id="LogOffLnk">Sair</button>');
  assert.equal(f.read(0).identidadeConfirmada,false);
  assert.equal(f.read(0,f.req).tipo,'mudou');
  f.doc.querySelectorAll('#LogOffLnk').forEach(el=>el.remove());
  assert.equal(f.read(0).identidadeConfirmada,false);
  assert.deepEqual(f.saves,[]);
  f.doc.defaultView.close();
});
test('mudanças concorrentes, duplicações ou sessão inválida impedem Aplicar',()=>{
  for(const mutate of [
    f=>f.show(form(1,'Alvo','03')),
    f=>f.show(form(1,'Alvo','01')+form(2,'Outra','01')),
    f=>f.show(form(1,'Alvo','01')+form(2,'Alvo','02')),
    f=>f.show(form(1,'Alvo','01').replace('Banir Acesso à Internet','URL Lista Negra')),
    f=>f.doc.getElementById('StartHour:1').selectedIndex=1,
    f=>f.doc.getElementById('Time_Day_M:1').checked=false,
    f=>f.doc.getElementById('LogOffLnk').remove(),
    f=>f.doc.getElementById('Btn_apply_ParentCtrl:1').remove(),
    f=>f.doc.getElementById('Enable1:ParentCtrl:1').onclick=()=>f.doc.getElementById('EndHour:1').selectedIndex=1
  ]){
    const f=fixture();
    mutate(f);
    assert.equal(f.read(0,f.req).tipo,'mudou');
    assert.deepEqual(f.saves,[]);
  }
});
test('leitura vazia ou parcial após Aplicar conserva o alvo sem repetir o envio',()=>{
  const {doc,read,saves,req}=fixture();
  assert.equal(read(0,req).tipo,'enviado');
  const root=doc.querySelector('#ParentCtrl_container');
  root.innerHTML='Criar Novo Item';
  assert.equal(read(3,null,req.ref).regras.length,0);
  root.innerHTML=form(1,'Outra','02');
  assert.notEqual(read(3,null,req.ref).regras[0].ref,req.ref);
  root.innerHTML+=form(5,'Alvo','01',true);
  const result=read(3,null,req.ref).regras[1];
  assert.equal(result.ref,req.ref);
  assert.equal(result.estado,'ligado');
  assert.equal(saves.length,1);
});
test('esperar pelo botão habilitado não dispara gravação',()=>{
  const {doc,read,saves,req}=fixture();
  const apply=doc.getElementById('Btn_apply_ParentCtrl:1');
  apply.disabled=true;
  const probe={...req,fase:'pronto'};
  assert.equal(read(0,probe).tipo,'aguarde');
  apply.disabled=false;
  assert.equal(read(0,probe).tipo,'pronto');
  assert.equal(saves.length,0);
  assert.equal(read(0,req).tipo,'enviado');
  assert.equal(saves.length,1);
});

test('primeira consulta retoma da página inicial já carregada sem clicar em Início',()=>{
  const {doc,read}=page();
  doc.body.insertAdjacentHTML('beforeend',
    '<div id="LogOffLnk"></div><button id="homePage">Início</button><h1>Dispositivos WLAN</h1>');
  let clicks=0;
  doc.getElementById('homePage').onclick=()=>clicks++;
  assert.equal(read(-3).numero,0);
  assert.equal(clicks,0);
});

test('releitura não aceita tela home enquanto lista antiga está visível',()=>{
  const {doc,read,render}=page();
  render(row(1,'Aurora',true,false));
  doc.body.insertAdjacentHTML('beforeend',
    '<div id="LogOffLnk"></div><button id="homePage">Início</button><h1>Dispositivos WLAN</h1>');
  assert.equal(read(-3).numero,-1);
  assert.equal(read(-1).tipo,'aguarde');
  doc.getElementById('ParentCtrl_container').hidden=true;
  assert.equal(read(-1).numero,0);
});

test('tema Neon preserva o formulário original e não toca na senha ou no envio',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<form method="post" action="/original"><input name="usuario" type="text"><input type="password"><button type="submit">Entrar</button></form>';
  const form=doc.querySelector('form'), senha=form.querySelector('input[type=password]');
  let submissions=0;
  form.addEventListener('submit',()=>submissions++);
  Object.defineProperty(senha,'value',{get(){throw Error('senha não pode ser lida')},set(){throw Error('senha não pode ser alterada')}});
  assert.equal(read(0,null,null,true).tipo,'login');
  assert.ok(doc.getElementById('controlepais-neon-login'));
  assert.equal(read(0,null,null,-1).tema,false);
  assert.equal(doc.querySelector('form'),form);
  assert.equal(read(0,null,null,1).tema,true);
  assert.equal(read(0,null,null,1).tipo,'login');
  assert.equal(doc.querySelectorAll('#controlepais-neon-login').length,1);
  assert.equal(doc.querySelector('form'),form);
  assert.equal(form.getAttribute('action'),'/original');
  assert.equal(submissions,0);
  form.remove();
  read(0);
  assert.equal(doc.getElementById('controlepais-neon-login'),null);
});

test('tema não estiliza tela autenticada ou outra origem',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<input type="password"><button id="LogOffLnk">Sair</button>';
  assert.equal(read(0,null,null,true).tipo,'aguarde');
  assert.equal(doc.getElementById('controlepais-neon-login'),null);
  const outside=page('https://example.invalid/');
  outside.doc.body.innerHTML='<input type="password">';
  assert.equal(outside.read(0,null,null,true).tipo,'bloqueado');
  assert.equal(outside.doc.getElementById('controlepais-neon-login'),null);
});


test('cartão mantém alertas e só esconde elementos decorativos',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<header>Marca</header><footer><span role="alert">Confira seu login</span></footer><footer id="page_footer">F670L</footer>'+
    '<div><input type="text"><input type="password"><input type="button" value="Entrar"></div>';
  assert.equal(read(0,null,null,1).tema,true);
  assert.ok(doc.querySelector('header').classList.contains('controlepais-enfeite'));
  assert.ok(!doc.querySelector('footer').classList.contains('controlepais-enfeite'));
  assert.ok(doc.querySelector('footer').classList.contains('controlepais-neon-band'));
  assert.equal(read(0,null,null,-1).tema,false);
  assert.ok(!doc.querySelector('header').classList.contains('controlepais-enfeite'));
});

test('estrutura desconhecida continua com o acesso oficial sem alterações',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<div><input type="password"></div>';
  assert.equal(read(0,null,null,1).tema,false);
  assert.equal(doc.querySelector('.controlepais-neon-form'),null);
});

test('Entrar fica no centro do cartão mesmo quando a célula original está deslocada',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<form><input type="text"><input type="password"><button type="button">Ajuda</button><button type="submit">Entrar</button></form>';
  const form=doc.querySelector('form'), entrar=doc.querySelector('[type=submit]');
  let largura=300;
  form.getBoundingClientRect=()=>({left:10,width:largura});
  entrar.getBoundingClientRect=()=>({left:36+(parseFloat(entrar.style.getPropertyValue('--controlepais-centralizar'))||0),width:100});
  assert.equal(read(0,null,null,1).tema,true);
  assert.equal(entrar.style.getPropertyValue('--controlepais-centralizar'),'74.0px');
  read(0);
  assert.equal(entrar.style.getPropertyValue('--controlepais-centralizar'),'74.0px');
  largura=360;
  read(0);
  assert.equal(entrar.style.getPropertyValue('--controlepais-centralizar'),'104.0px');
  assert.ok(!doc.querySelector('[type=button]').classList.contains('controlepais-entrar'));
  read(0,null,null,-1);
  assert.equal(entrar.style.getPropertyValue('--controlepais-centralizar'),'');
  assert.equal(entrar.closest('form'),form);
});

test('tema alinha os dois campos e remove as alterações no formulário original',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<form><table><tr><td><label for="u">Usuário</label></td><td><input id="u" type="text"></td></tr>'+
    '<tr><td><label for="p">Senha</label></td><td><input id="p" type="password"></td></tr>'+
    '<tr><td><button type="submit">Entrar</button></td></tr></table></form>';
  const inputs=[...doc.querySelectorAll('input')];
  for(const input of inputs) Object.defineProperty(input,'value',{get(){throw Error('campo não deve ser lido')}});
  assert.equal(read(0,null,null,1).tema,true);
  assert.equal(doc.querySelectorAll('.controlepais-campo').length,2);
  assert.equal(doc.querySelectorAll('.controlepais-rotulo').length,2);
  assert.equal(doc.querySelectorAll('.controlepais-linha').length,2);
  assert.equal(doc.querySelectorAll('.controlepais-tabela').length,1);
  assert.equal(read(0,null,null,-1).tema,false);
  assert.equal(doc.querySelectorAll('[class^="controlepais"]').length,0);
  assert.deepEqual([...doc.querySelectorAll('input')],inputs);
});

test('login salvo: captura explícita e envio original, sem ler campos no ciclo normal',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<form action="/original"><input name="u" type="text"><input name="p" type="password"><button type="submit">Entrar</button></form>';
  const user=doc.querySelector('[name=u]'), pass=doc.querySelector('[name=p]');
  let submits=0;
  doc.forms[0].addEventListener('submit',e=>{e.preventDefault();submits++;});
  user.value='teste'; pass.value='senha-ficticia';
  assert.equal(read(0).tipo,'login');
  const captured=read(0,null,null,0,{mode:'capture'});
  assert.equal(captured.tipo,'login_capturado');
  assert.equal(captured.usuario,'teste');
  assert.equal(captured.senha,'senha-ficticia');
  assert.equal(submits,0);
  assert.equal(read(0,null,null,0,{mode:'submit',usuario:'teste',senha:'senha-ficticia',auto:false}).tipo,'login_enviado');
  assert.equal(submits,1);
});
test('relogin automático preenche formulário original só se vazio e não repete envio',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<form action="/original"><input type="text"><input type="password"><button type="submit">Entrar</button></form>';
  let submits=0;
  doc.forms[0].addEventListener('submit',e=>{e.preventDefault();submits++;});
  const action={mode:'submit',usuario:'teste',senha:'senha-ficticia',auto:true};
  assert.equal(read(0,null,null,0,action).tipo,'login_enviado');
  assert.equal(doc.querySelector('[type=password]').value,'senha-ficticia');
  assert.equal(read(0,null,null,0,action).tipo,'login_editado');
  assert.equal(submits,1);
});
test('login salvo não envia credenciais a outra origem ou formulário ambíguo',()=>{
  const action={mode:'submit',usuario:'teste',senha:'senha-ficticia',auto:true};
  for(const html of [
    '<form action="https://example.invalid/"><input type="text"><input type="password"><button type="submit">Entrar</button></form>',
    '<form><input type="text"><input type="text"><input type="password"><button type="submit">Entrar</button></form>',
    '<form><input type="text"><input type="password"><button type="submit">Entrar</button><button type="submit">Entrar</button></form>',
    '<form><input type="text"><input type="password"><button type="submit" disabled>Entrar</button></form>'
  ]){
    const {doc,read}=page(); doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+html;
    assert.equal(read(0,null,null,0,action).tipo,'login_inseguro');
    assert.equal(doc.querySelector('[type=password]').value,'');
  }
  const other=page('https://example.invalid/');other.doc.body.innerHTML='<input type=password>';
  assert.equal(other.read(0,null,null,0,action).tipo,'bloqueado');
});

test('firmware diferente é rejeitado sem ações de escrita',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">Outro modelo X123</footer><button id="LogOffLnk"></button><button id="parentCtrl">Controle</button>';
  let clicks=0;
  doc.querySelector('#parentCtrl').onclick=()=>clicks++;
  assert.equal(read(0).tipo,'incompativel');
  assert.equal(clicks,0);
});
test('tema claro não altera o formulário nem solicita credenciais',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<form><input type="text"><input type="password"><button type="submit">Entrar</button></form>';
  assert.equal(read(0,null,null,2).tema,true);
  assert.ok(doc.getElementById('controlepais-neon-login').textContent.includes('#f8fbff'));
  assert.equal(doc.querySelector('[type=password]').value,'');
});


test('faixa branca e wrappers legados recebem tema sem remover alerta nem campos',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<div id="loginHeader" style="background:#fff">Marca do roteador</div>'+
    '<div id="shell" style="background:white"><div id="notice" role="alert">Confira seu login</div>'+
    '<form action="/original"><input type="text"><input type="password"><button type="submit">Entrar</button></form></div>';
  const user=doc.querySelector('input[type=text]'), secret=doc.querySelector('input[type=password]');
  Object.defineProperty(secret,'value',{get(){throw Error('senha não pode ser lida')}});
  assert.equal(read(0,null,null,1).tema,true);
  assert.ok(doc.querySelector('#loginHeader').classList.contains('controlepais-enfeite'));
  assert.ok(doc.querySelector('#shell').classList.contains('controlepais-neon-wrap'));
  assert.ok(!doc.querySelector('#notice').classList.contains('controlepais-enfeite'));
  assert.equal(doc.querySelector('input[type=text]'),user);
  assert.equal(doc.querySelector('input[type=password]'),secret);
  assert.ok(doc.getElementById('controlepais-neon-login').textContent.includes('background-image:none'));
  assert.equal(read(0,null,null,2).tema,true);
  assert.ok(doc.getElementById('controlepais-neon-login').textContent.includes('#f8fbff'));
  assert.equal(read(0,null,null,-1).tema,false);
  assert.ok(!doc.querySelector('#shell').classList.contains('controlepais-neon-wrap'));
  assert.ok(!doc.querySelector('#loginHeader').classList.contains('controlepais-enfeite'));
  assert.equal(doc.querySelector('form').getAttribute('action'),'/original');
});

test('fachada nativa detecta sem ler credenciais e usa um único envio real',()=>{
  const {doc,read}=page();
  doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+ '<img alt="ZTE"><a>English</a><a>Português</a><form action="/login"><input type="text"><input type="password"><button type="submit">Entrar</button></form>';
  let submits=0;
  const user=doc.querySelector('input[type=text]'), pass=doc.querySelector('input[type=password]');
  Object.defineProperty(user,'value',{configurable:true,get(){throw Error('probe não pode ler usuário')}});
  Object.defineProperty(pass,'value',{configurable:true,get(){throw Error('probe não pode ler senha')}});
  assert.equal(read(0,null,null,0,{mode:'probe'}).tipo,'login_nativo');
  delete user.value;delete pass.value;
  doc.forms[0].addEventListener('submit',e=>{e.preventDefault();submits++;});
  assert.equal(submits,0);
  assert.equal(read(0,null,null,0,{mode:'native',usuario:'adulto-fixture',senha:'senha-fixture'}).tipo,'login_enviado');
  assert.equal(user.value,'adulto-fixture');
  assert.equal(pass.value,'senha-fixture');
  assert.equal(submits,1);
});
test('fachada nativa recusa desafios, campos extras e origem ambígua sem enviar',()=>{
  const base='<form action="/login"><input type="text"><input type="password">';
  const end='<button type="submit">Entrar</button></form>';
  for (const html of [
      base+'<input name="otp" type="number">'+end,
      base+'<select><option>Opção extra</option></select>'+end,
      base+end+'<img alt="CAPTCHA">',
      base+end+'<iframe></iframe>',
      '<form action="https://example.invalid/"><input type="text"><input type="password">'+end
  ]) {
    const {doc,read}=page();doc.body.innerHTML='<footer id="page_footer">F670L</footer>'+html;
    let hits=0;doc.forms[0].addEventListener('submit',e=>{e.preventDefault();hits++;});
    assert.equal(read(0,null,null,0,{mode:'probe'}).tipo,'login_inseguro');
    assert.equal(read(0,null,null,0,{mode:'native',usuario:'fixture',senha:'fixture'}).tipo,'login_inseguro');
    assert.equal(doc.querySelector('[type=password]').value,'');
    assert.equal(hits,0);
  }
});

test('classifica horário sem fingir bloqueio atual ou revelar horários brutos',()=>{
  function plan(startHour,startMin,endHour,endMin,allDays=true){
    const f=editorPage(form(1,'Aparelho','01',true));
    for(const [id,value] of Object.entries({StartHour:startHour,StartMin:startMin,EndHour:endHour,EndMin:endMin})){
      const select=f.doc.getElementById(id+':1');
      select.replaceChildren();
      const option=f.doc.createElement('option');
      option.textContent=String(value).padStart(2,'0');
      select.append(option);
    }
    if(!allDays){
      f.doc.getElementById('EveryDay:1').checked=false;
      f.doc.getElementById('Time_Day_M:1').checked=false;
    }
    return f.read(0).regras[0];
  }
  const integral=plan(0,0,24,0);
  assert.equal(integral.periodo,'integral');
  assert.equal(plan(0,0,23,59).periodo,'agendado');
  assert.equal(plan(22,0,7,0).periodo,'agendado');
  assert.equal(plan(0,0,24,0,false).periodo,'agendado');
  assert.equal(plan(1,1,1,1).periodo,'incerto');
  assert.equal(plan(1,1,1,1).periodoCodigo,'EXTREMOS_IGUAIS');
  assert.equal(plan(8,0,24,1).periodo,'incerto');
  assert.equal(plan(8,0,24,1).periodoCodigo,'FAIXA');
  assert.equal(plan(8,0,8,'invalid').periodo,'incerto');
  assert.equal(plan(8,0,8,'invalid').periodoCodigo,'FORMATO');
  assert.equal(integral.periodoCodigo,'INTEGRAL');
  const noDays=editorPage(form(1,'Aparelho','01',true));
  const noDaysEnd=noDays.doc.getElementById('EndHour:1');
  noDaysEnd.replaceChildren();
  const noDaysOption=noDays.doc.createElement('option');
  noDaysOption.textContent='02';
  noDaysEnd.append(noDaysOption);
  for(const day of ['Time_Day_Su','Time_Day_M','Time_Day_T','Time_Day_We','Time_Day_Th','Time_Day_Fri','Time_Day_Sa']) {
    noDays.doc.getElementById(day+':1').checked=false;
  }
  assert.equal(noDays.read(0).regras[0].periodoCodigo,'TODOS_SEM_MARCAS');
  assert.equal(noDays.read(0).regras[0].periodo,'incerto');
  noDays.doc.getElementById('EveryDay:1').checked=false;
  assert.equal(noDays.read(0).regras[0].periodoCodigo,'SEM_DIAS');
  assert.ok(!Object.keys(integral).some(k=>/dia|hora|mac|start|end|vinculo/i.test(k)));
});

test('regra sem IPv4 e cliente desconhecido com nome igual não provam identidade',()=>{
  const f=fixture();
  for (const address of ['', '192.0.2.10']) {
    const rows=f.show(form(1,'Alvo','01')+
      '<table><tr><td>Alvo</td><td>02:00:00:00:00:02</td><td>'+address+'</td></tr></table>');
    assert.equal(rows.length,1);
    assert.ok(!Object.keys(rows[0]).some(k=>/^(ip|ipv4|cliente|mac|host)$/i.test(k)));
    assert.ok(!JSON.stringify(rows).includes('192.0.2.10'));
    assert.equal(f.saves.length,0);
  }
});

// Sanitized F670L status tables. The vendor can collapse WLAN when LAN opens.
function statusScan(extra='',rules=form(7,'Regra antiga','01'),lan='02:00:00:00:00:04',firmware='V9.0.11P3N10',keep=false,missing='',url=undefined,lateMs=0,controllerIp=undefined,redrawMs=0) {
  const f=editorPage(rules,url), d=f.doc, clicks=[];
  const rulesPanel=d.getElementById('ParentCtrl_container');
  const field=(id,v)=>'<span id="'+id+'">'+v+'</span>';
  function client(i,mac,ip,wlan=true){
    const id=wlan?'Wlan_ClientStat':'LANDevs', suffix=(wlan?':':':LANDevs:')+i;
    return '<div id="template_'+id+'_'+i+'">'+field('HostName'+suffix,'Host '+i)+
      field('AliasName'+suffix,'')+field('IPAddress'+suffix,ip)+field('MACAddress'+suffix,mac)+
      field((wlan?'BAND':'IPV6Address')+suffix,'')+'</div>';
  }
  d.getElementById('page_footer').textContent='F670L '+firmware;
  d.body.insertAdjacentHTML('beforeend',['localnet','localNetStatus','Wlan_ClientStatBar','LANDevsBar',
    'internet','parentCtrl','addInstBar_ParentCtrl'].map(id=>'<button id="'+id+'"></button>').join('')+
    '<div hidden id="Wlan_ClientStat_container">'+client(2,'02:00:00:00:00:01','192.0.2.1')+
    client(5,'02-00-00-00-00-02','192.0.2.2')+client(8,'02:00:00:00:00:03','192.0.2.3')+
    (typeof extra==='function'?extra(client):extra)+'</div><div hidden id="LANDevs_container">'+
    client(9,lan,'999.0.0.1',false)+'</div>');
  d.addEventListener('click',e=>{
    const id=e.target.id; clicks.push(id);
    if(id==='localnet') rulesPanel.hidden=true;
    if(id==='Wlan_ClientStatBar') {
      e.target.setAttribute('aria-expanded','true');
      d.getElementById('Wlan_ClientStat_container').hidden=false;
    }
    if(id==='LANDevsBar') {
      d.getElementById('Wlan_ClientStat_container').hidden=true;
      d.getElementById('LANDevs_container').hidden=false;
    }
    if(id==='internet') d.getElementById('parentCtrl').hidden=false;
    if(id==='parentCtrl') rulesPanel.hidden=false;
  });
  d.getElementById('parentCtrl').hidden=true;
  if(missing) d.getElementById(missing+'_container').replaceChildren();
  let time=0;
  const wlan=d.getElementById('Wlan_ClientStat_container');
  const delayed=lateMs?wlan.innerHTML:null;
  const original=redrawMs?wlan.innerHTML:null;
  if(delayed)wlan.replaceChildren();
  if(original)wlan.lastElementChild.remove();
  let restored=false,replaced=false;
  d.defaultView.Date.now=()=>time;
  let step=10,result;
  for(let i=0;i<140;i++){
    time+=120;
    if(delayed&&!restored&&time>=lateMs){wlan.innerHTML=delayed;restored=true;}
    if(original&&!replaced&&step===14&&time>=redrawMs){
      const oldBar=d.getElementById('Wlan_ClientStatBar');
      const newBar=oldBar.cloneNode(true);
      newBar.removeAttribute('aria-expanded');
      oldBar.replaceWith(newBar);
      const fresh=wlan.cloneNode(false);
      fresh.hidden=true;
      fresh.innerHTML=original;
      wlan.replaceWith(fresh);
      replaced=true;
    }
    result=f.read(step,null,null,null,null,'scan',0,controllerIp);
    if(result.tipo==='passo') step=result.numero;
    else if(result.tipo!=='aguarde') break;
  }
  assert.ok(!f.read(0).clientes);
  if(keep) return {result,clicks,f};
  d.defaultView.close();
  return {result,clicks};
}
test('consulta WLAN e LAN, associa apenas por MAC e omite IP ausente',()=>{
  const {result,clicks}=statusScan();
  assert.deepEqual(clicks,['localnet','Wlan_ClientStatBar','LANDevsBar','internet','parentCtrl']);
  assert.deepEqual(Array.from(result.clientes,c=>c.regra),[0,-1,-1,-1]);
  assert.equal(result.clientes[0].nome,'Regra antiga');
  assert.equal(result.clientes[3].ip,'');
  assert.equal(result.clientes[1].ip,'192.0.2.2');
  assert.ok(!JSON.stringify(result).includes('02:00:00'));
  assert.equal(result.regras.length,1);
  assert.ok(result.regras[0].ref);
});
test('quatro regras sem correspondência não recebem IP mesmo com nome igual',()=>{
  const rules=['10','11','12','13'].map((v,i)=>form(i,'Host '+(i+2),v)).join('');
  const {result}=statusScan('',rules);
  assert.ok(result.clientes.every(c=>c.regra===-1));
  assert.ok(result.regras.every(r=>!r.ip));
});
test('deduplica amostras idênticas e recusa MAC conflitante, inválido ou regra incompleta',()=>{
  const duplicate=c=>c(12,'02:00:00:00:00:01','192.0.2.1').replace('Host 12','Host 2');
  assert.equal(statusScan(duplicate).result.clientes.length,4);
  for (const {result} of [statusScan('',undefined,'02:00:00:00:00:02'),
          statusScan('',undefined,'FF:FF:FF:FF:FF:FF'),statusScan('',row(7,'Falha',false,true))]) {
    assert.equal(result.parcial,true);
    assert.ok(result.clientes.length>=3);
    assert.ok(result.clientes.every(c=>c.regra===-2 && !c.pick && !c.mac));
  }
  assert.equal(statusScan('',form(1,'A','01')+form(2,'B','01')).result.clientes[0].regra,-2);
  assert.equal(statusScan(c=>c(14,'02:00:00:00:00:07','192.0.2.1')).result.clientes[0].ip,'');
  assert.equal(statusScan('',undefined,undefined,'V9.0.11P3N101').clicks.length,0);
  assert.equal(statusScan('',undefined,undefined,'V9.0.11P3N10-beta').clicks.length,0);
});

const createJs=require('node:fs').readFileSync('app/src/staging/assets/router/zte_create.js','utf8');
function creation(mode='',override={},url=undefined) {
  const original=['11','12','13','14'].map((unit,i)=>form(i,'Original'+i,unit,i===1)).join('');
  const {result,f}=statusScan('',original,undefined,undefined,true,'',url);
  const d=f.doc,w=d.defaultView, create=w.eval(createJs), panel=d.getElementById('ParentCtrl_container');
  const draft=17, suffix=':'+draft;
  const get=k=>d.getElementById(k+suffix);
  let writes=0, opened=0, selected=0, lateSavedGroup=null;
  const request={ref:result.clientes[0].pick,name:'WFLAB1230',mask:9,start:1330,end:1340,...override};
  const click=d.getElementById('addInstBar_ParentCtrl');
  click.onclick=()=>{
    opened++;
    panel.insertAdjacentHTML('beforeend',form(draft,'','00'));
    get('instName_ParentCtrl').textContent='Novo item';
    get('FilterMode').selectedOptions[0].value='NotAllowed';
    for(const box of get('changeArea_MACFilter').querySelectorAll('input[type=checkbox]')) box.checked=false;
    for(const key of ['StartHour','EndHour','StartMin','EndMin']){
      get(key).innerHTML=Array.from({length:key.endsWith('Min')?60:24},(_,i)=>'<option>'+String(i).padStart(2,'0')+'</option>').join('');
      if(key.startsWith('End'))get(key).selectedIndex=get(key).options.length-1;
    }
    const tail=':ChildId:ParentCtrl'+suffix;
    get('changeArea_MACFilter').insertAdjacentHTML('beforeend','<div id="div_Child'+suffix+'">'+
      '<a class="_LuQUID_SelAccessDevice">Selecionar</a><div hidden class="_LuQUID_AccessDeviceList" name="_LuQUID_AccessDeviceInfo'+tail+'">'+
      ['02','01','03','04'].map((u,j)=>'<p id="_LuQUID_template_AccessDeviceInfo'+tail+'_'+j+'">'+
        '<span id="_LuQUID_StrMACAddress'+tail+':'+j+'">02:00:00:00:00:'+(mode==='duplicate'?'01':u)+'</span>'+
        '<input type="radio" id="_LuQUID_AccessDeviceRadio'+tail+':'+j+'"></p>').join('')+'</div></div>');
    const chooser=get('div_Child');
    chooser.querySelector('a').onclick=()=>{chooser.querySelector('div').hidden=false;};
    chooser.querySelectorAll('input').forEach((radio,i)=>radio.onclick=()=>{
      selected++;
      assert.equal(i,1);
      get('sub_ChildId5').value=mode==='wrongMac'?'09':'01';
      if(mode==='changed') d.getElementById('Name:ParentCtrl:0').value='Changed';
    });
    if(mode==='enabled')get('Enable1:ParentCtrl').click();
    if(mode==='wrongMode')get('FilterMode').selectedOptions[0].value='Other';
    get('Btn_apply_ParentCtrl').onclick=()=>{
      writes++;
      if(mode==='timeout')return;
      get('instName_ParentCtrl').textContent=get('Name:ParentCtrl').value;
      if(mode==='late-save') {
        lateSavedGroup=get('topLine_ParentCtrl').closest('.form_content');
        lateSavedGroup.remove();
      }
    };
  };
  d.getElementById('parentCtrl').onclick=()=>{
    if(mode==='lost')get('topLine_ParentCtrl').closest('.form_content').remove();
    if(mode==='different')get('StartMin').options[11].selected=true;
    if(mode==='mutated')d.getElementById('Time_Day_M:1').checked=false;
  };
  if(mode==='expired')w[Symbol.for('controlepais.picks')].until=0;
  if(mode==='firmware')d.getElementById('page_footer').textContent='F670L V9.0.11P3N11';
  if(mode==='firmware-suffix')d.getElementById('page_footer').textContent='F670L V9.0.11P3N10-beta';
  if(mode==='model-suffix')d.getElementById('page_footer').textContent='F670L-PLUS V9.0.11P3N10';
  if(mode==='conflicting')d.getElementById('page_footer').textContent='F670L F670L2 V9.0.11P3N10';
  if(mode==='footer-duplicate')d.getElementById('page_footer').insertAdjacentHTML('afterend','<footer id="page_footer">F670L V9.0.11P3N10</footer>');
  if(mode==='logout')d.getElementById('LogOffLnk').remove();
  let reply=create('fixture',request);
  for(let i=0;i<22 && ['sent','wait'].includes(reply.tipo);i++) {
    if(i===9 && lateSavedGroup) { panel.appendChild(lateSavedGroup); lateSavedGroup=null; }
    if(i===15) {
      const state=w[Symbol.for('controlepais.create')];
      if(state)state.until=0;
    }
    reply=create('fixture',null);
  }
  const retry=create('fixture',request);
  assert.equal(retry.tipo,'unconfirmed');
  if(reply.tipo==='confirmed'){
    assert.ok(get('Enable0:ParentCtrl').checked);
    assert.ok(!get('Enable1:ParentCtrl').checked);
    assert.equal(get('Name:ParentCtrl').value,request.name);
    assert.ok(get('Time_Day_M').checked && get('Time_Day_Th').checked);
    assert.ok(!get('EveryDay').checked);
    assert.equal(get('StartMin').value,'10');
    assert.equal(get('EndMin').value,'20');
    assert.equal(f.read(0).regras.length,5);
  }
  w.close();
  return [reply.tipo,writes,opened,selected];
}
test('criação desativada por MAC com índice dinâmico, inventário e releitura',()=>{
  assert.deepEqual(creation(),['confirmed',1,1,1]);
  assert.deepEqual(creation('late-save'),['confirmed',1,1,1]);
  assert.equal(creation('',{name:'X'})[0],'confirmed');
  assert.equal(creation('',{name:'A123456789'})[0],'confirmed');
});
test('rejeita nome, horário, sessão, firmware ou referência inválidos antes do rascunho',()=>{
  for(const change of [{name:''},{name:'original1'},{name:'01234567890'},{name:' X'},{mask:0},{mask:128},
    {start:1400,end:200},{start:0,end:1439},{start:1340},{ref:'unknown'}])
    assert.deepEqual(creation('',change),['unconfirmed',0,0,0]);
  for(const mode of ['expired','firmware','firmware-suffix','model-suffix','conflicting','footer-duplicate','logout'])assert.deepEqual(creation(mode),['unconfirmed',0,0,0]);
});
test('cliente ambíguo, MAC errado, concorrência e padrões inseguros não gravam',()=>{
  for(const mode of ['duplicate','wrongMac','changed','enabled','wrongMode'])
    assert.deepEqual(creation(mode).slice(0,2),['unconfirmed',0],mode);
});
test('timeout e divergência pós-gravação nunca confirmam ou reenviam',()=>{
  for(const mode of ['timeout','lost','different','mutated'])
    assert.deepEqual(creation(mode).slice(0,2),['unconfirmed',1],mode);
});

test('missing LAN or WLAN retains only verified clients without write capabilities',()=>{
  for(const section of ['Wlan_ClientStat','LANDevs']){
    const {result}=statusScan('',undefined,undefined,undefined,false,section);
    assert.equal(result.parcial,true);
    assert.equal(result.clientes.length,section==='LANDevs'?3:1);
    assert.ok(result.clientes.every(c=>c.regra===-2&&!c.pick&&!c.mac));
  }
});
test('unknown name with a valid MAC and IP requires no inferred identity',()=>{
  const {result}=statusScan(c=>c(19,'02:00:00:00:00:07','192.0.2.17').replace('Host 19','unknown'));
  assert.equal(result.clientes[3].nome,'Desconhecido');
  assert.equal(result.clientes[3].ip,'192.0.2.17');
});
test('SSID and LAN port labels are not device names, fallback to a meaningful alias',()=>{
  const {result}=statusScan(c=>
    c(19,'02:00:00:00:00:07','192.0.2.17').replace('Host 19','SSID5').replace('AliasName:19"></span>','AliasName:19">Notebook Sala</span>')+
    c(20,'02:00:00:00:00:08','192.0.2.18').replace('Host 20','LAN2').replace('AliasName:20"></span>','AliasName:20">SSID1</span>'));
  assert.equal(result.clientes[3].nome,'Notebook Sala');
  assert.equal(result.clientes[4].nome,'Desconhecido');
  assert.equal(result.clientes[4].ip,'192.0.2.18');
});
test('a delayed WLAN table is included rather than discarded at 2.6 seconds',()=>{
  const {result}=statusScan('',undefined,undefined,undefined,false,'',undefined,4600);
  assert.equal(result.parcial,undefined);
  assert.deepEqual(Array.from(result.clientes,c=>c.regra),[0,-1,-1,-1]);
});
test('opaque new-device pick has bounded drafting time and exact-rule revalidation',()=>{
  const {result,f}=statusScan('',undefined,undefined,undefined,true);
  const w=f.doc.defaultView;
  const choices=w[Symbol.for('controlepais.picks')];
  const remaining=choices.until-w.Date.now();
  assert.ok(remaining>179000&&remaining<=180000);
  assert.ok(choices.map.has(result.clientes[1].pick));
  assert.ok(!JSON.stringify(result).includes('02:00:00'));
  w.close();
});


test('ZTE em endereços alternativos exige identidade exata antes de aceitar credenciais',()=>{
  const formHtml='<form action="/login"><input type="text"><input type="password"><button type="submit">Entrar</button></form>';
  const action={mode:'native',usuario:'fixture',senha:'fixture-test'};
  for(const ip of ['192.168.1.1','192.168.0.1','10.0.0.1','192.168.3.1','192.168.15.1','172.16.42.1']) {
    const f=page('http://'+ip+'/'),d=f.doc;
    d.body.innerHTML=formHtml;
    let hits=0;d.forms[0].addEventListener('submit',event=>{event.preventDefault();hits++});
    assert.equal(f.read(0,null,null,0,{mode:'probe'}).tipo,'incompativel');
    assert.equal(f.read(0,null,null,0,action).tipo,'incompativel');
    assert.equal(d.querySelector('input[type=password]').value,'');assert.equal(hits,0);
    d.body.insertAdjacentHTML('beforeend','<footer id="page_footer">F670L V9.0.11P3N10-beta</footer>');
    assert.equal(f.read(0,null,null,0,action).tipo,'incompativel');assert.equal(hits,0);
    d.getElementById('page_footer').textContent='F670L';
    d.title='Outro roteador';
    assert.equal(f.read(0,null,null,0,action).tipo,'incompativel');assert.equal(hits,0);
    d.title='F670L';
    assert.equal(f.read(0,null,null,0,{mode:'probe'}).tipo,'login_nativo');
    assert.equal(f.read(0,null,null,0,action).tipo,'login_enviado');assert.equal(hits,1);
    d.defaultView.close();
  }
});
test('ZTE autenticado tem o mesmo leitor em endereços privados distintos e não em endereços públicos',()=>{
  for(const ip of ['192.168.0.1','10.0.0.1','172.16.42.1','192.168.15.1']) {
    const f=editorPage(row(7,'Fixture',false,true),'http://'+ip+'/');
    assert.equal(f.read(0).identidadeConfirmada,true);
    assert.equal(f.read(0).regras[0].nome,'Fixture');
    f.doc.defaultView.close();
  }
  for(const url of ['http://8.8.8.8/','http://192.168.0.1.example/','http://192.168.0.1:8080/','https://192.168.0.1/']) {
    const f=page(url);assert.equal(f.read(0).tipo,'bloqueado');f.doc.defaultView.close();
  }
});
test('criação simulada só usa o firmware exato em gateway alternativo, sem mudar regras anteriores',()=>{
  assert.deepEqual(creation('',{},'http://192.168.0.1/'),['confirmed',1,1,1]);
  assert.deepEqual(creation('firmware',{},'http://192.168.0.1/'),['unconfirmed',0,0,0]);
});


test('controller IPv4 absent or duplicated forbids new-device references',()=>{
  for(const {result} of [statusScan('',undefined,undefined,undefined,false,'',undefined,0,''),
        statusScan('',undefined,undefined,undefined,false,'',undefined,0,'192.0.2.99'),
        statusScan(c=>c(19,'02:00:00:00:00:07','192.0.2.2'),undefined,undefined,undefined,false,'',undefined,0,'192.0.2.2')]) {
    assert.equal(result.controllerSeen,false);
    assert.equal(result.parcial,true);
    assert.ok(result.clientes.every(c=>c.regra===-2&&!c.pick));
  }
  const {result}=statusScan('',undefined,undefined,undefined,false,'',undefined,0,'192.0.2.2');
  assert.equal(result.controllerSeen,true);
  assert.equal(result.parcial,undefined);
  assert.ok(result.clientes[1].pick);
});


test('late status redraw closes WLAN: reopen the new bar and read the fresh inventory',()=>{
  const {result,clicks}=statusScan('',undefined,undefined,undefined,false,'',undefined,0,'192.0.2.3',840);
  assert.equal(result.parcial,undefined);
  assert.equal(result.controllerSeen,true);
  assert.equal(result.clientes.length,4);
  assert.equal(clicks.filter(id=>id==='Wlan_ClientStatBar').length,2);
  assert.ok(!clicks.includes('localNetStatus'));
});


test('reports only an authenticated local router wall clock with the observed format',()=>{
  const f=editorPage(form(7,'Test','01'));
  f.doc.body.insertAdjacentHTML('beforeend','<div id="timeArea" hidden>Hora atual: 2027-01-01T21:58</div>');
  assert.equal(f.read(0).routerClock,'2027-01-01T21:58');
  f.doc.getElementById('timeArea').textContent='Hora atual: Carregando...';
  assert.equal(f.read(0).routerClock,undefined);
  f.doc.defaultView.close();
});


test('creation refusal includes only a stable diagnostic code',()=>{
  const {f}=statusScan('',undefined,undefined,undefined,true);
  const create=f.doc.defaultView.eval(createJs);
  const refused=create('qa',{ref:'not-a-valid-pick',name:'QA',mask:1,start:1200,end:1210});
  assert.equal(refused.tipo,'unconfirmed');
  assert.equal(refused.reason,'ZTE_CREATE_REQUEST');
  assert.ok(!JSON.stringify(refused).includes('not-a-valid-pick'));
  f.doc.defaultView.close();
});

function scheduleEdit(mode='',override={}) {
  const original=form(1,'Alvo','11')+form(2,'Outra','12');
  const {f}=statusScan('',original,undefined,undefined,true);
  const d=f.doc,w=d.defaultView,create=w.eval(createJs);
  const get=(key,n=1)=>d.getElementById(key+':'+n);
  get('FilterMode').selectedOptions[0].value='NotAllowed';
  for(const key of ['StartHour','StartMin','EndHour','EndMin']){
    get(key).innerHTML=Array.from({length:key.endsWith('Min')?60:24},(_,i)=>
      '<option'+(i===(key==='EndHour'?20:key==='StartHour'?18:0)?' selected':'')+'>'+String(i).padStart(2,'0')+'</option>').join('');
  }
  const before=f.read(0);
  assert.equal(before.regras[0].scheduleEditable,true);
  const request={mode:'edit',ref:before.regras[0].ref,mask:5,start:540,end:600,...override};
  let writes=0,adds=0;
  const otherBefore=get('Name:ParentCtrl',2).value;
  d.getElementById('addInstBar_ParentCtrl').onclick=()=>adds++;
  get('Btn_apply_ParentCtrl').onclick=()=>{
    writes++;
    if(mode==='not-persisted')get('StartHour').options[18].selected=true;
  };
  d.getElementById('parentCtrl').onclick=()=>{
    if(mode==='other-mutated')get('Time_Day_M',2).checked=false;
    if(mode==='lost')get('topLine_ParentCtrl').closest('.form_content').remove();
  };
  if(mode==='expired')w[Symbol.for('controlepais.scheduleEdit')].until=0;
  if(mode==='stale')get('Name:ParentCtrl',2).value='Mudou';
  if(mode==='active')get('Enable1:ParentCtrl').click();
  if(mode==='firmware')d.getElementById('page_footer').textContent='F670L V9.0.11P3N11';
  let reply=create('edit-1',request);
  for(let i=0;i<23&&['sent','wait'].includes(reply.tipo);i++){
    if(i===16){
      const state=w[Symbol.for('controlepais.create')];
      if(state)state.until=0;
    }
    reply=create('edit-1',null);
  }
  assert.equal(create('edit-1',request).tipo,'unconfirmed');
  if(reply.tipo==='confirmed'){
    assert.equal(get('Name:ParentCtrl').value,'Alvo');
    assert.equal(get('Name:ParentCtrl',2).value,otherBefore);
    assert.equal(get('Enable0:ParentCtrl').checked,true);
    assert.equal(get('Time_Day_M').checked,true);
    assert.equal(get('Time_Day_We').checked,true);
    assert.equal(get('Time_Day_T').checked,false);
    assert.equal(get('StartHour').value,'09');
    assert.equal(get('EndHour').value,'10');
    assert.equal(f.read(0).regras.length,2);
  }
  w.close(); return [reply.tipo,writes,adds];
}
test('edita somente horários de uma regra desativada, uma gravação e releitura',()=>{
  assert.deepEqual(scheduleEdit(),['confirmed',1,0]);
});
test('edição recusa regra ativa, expirada, alterada externamente ou firmware diferente',()=>{
  for(const mode of ['expired','stale','active','firmware'])
    assert.deepEqual(scheduleEdit(mode),['unconfirmed',0,0],mode);
  for(const args of [{mask:0},{start:1200,end:800},{start:0,end:1439},{ref:'other'}])
    assert.deepEqual(scheduleEdit('',args),['unconfirmed',0,0]);
});
test('edição não reenvia nem confirma leitura perdida ou outra regra alterada',()=>{
  for(const mode of ['not-persisted','other-mutated','lost'])
    assert.deepEqual(scheduleEdit(mode),['unconfirmed',1,0],mode);
});
