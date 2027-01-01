(function tpLinkRead(step, edit, pending, theme, loginAction, scan, generation) {
  'use strict';
  // Android pins the active Wi-Fi gateway and enforces allowed transport.
  // This adapter checks the origin, then the router model and exact firmware,
  // without assigning a model to a particular IP address.
  const originMatch=/^http:\/\/(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3})$/.exec(location.origin);
  const parts=originMatch?.[1].split('.')||[];
  if(parts.length!==4 || parts.some(n=>!/^(0|[1-9][0-9]{0,2})$/.test(n)||Number(n)>255))return null;
  const [a,b]=parts.map(Number);
  if(!(a===10 || (a===172&&b>=16&&b<=31) || (a===192&&b===168)))return null;
  const model = 'TL-WR840N';
  const hardware = 'TL-WR840N v6 00000006';
  const firmware = '0.9.1 3.16 v004c.0 Build 171225 Rel.78450n';
  const normalized = s => String(s || '').replace(/\s+/g,' ').trim();
  const unique = (doc,selector) => { const nodes=doc.querySelectorAll(selector); return nodes.length===1 ? nodes[0] : null; };
  const visible = (doc,e) => !!e && e.getClientRects().length>0 && doc.defaultView.getComputedStyle(e).visibility==='visible';
  const sameDoc=(frame,path)=> {
    try {
      const d=frame && frame.contentDocument;
      return d && d.location.origin===location.origin && d.location.pathname===path && !d.location.search ? d : null;
    } catch (_) { return null; }
  };
  const isModel = d => { const e=unique(d,'#mnum'); return e && /^(Número do Modelo|Model No\.?|Model Number)\s*:?\s*TL-WR840N$/i.test(normalized(e.textContent)); };
  const rootModel=isModel(document);
  // Fixed diagnostic codes only: never include router data, credentials or identifiers.
  const incompatible=motivo=>({tipo:'incompativel',motivo});
  if (rootModel) {
    if (edit || pending) return incompatible('TP_WRITE_REFUSED');
    if (!loginAction) return {tipo:'login'};
    const bad={tipo:'login_inseguro',motivo:'TP_LOGIN_FORM'};
    const u=unique(document,'input#userName[type=text]'), p=unique(document,'input#pcPassword[type=password]');
    const btn=unique(document,'label#loginBtn'), label=unique(document,'span#loginBtnText');
    const title=unique(document,'#mname');
    const challenge='[id*="captcha" i],[name*="captcha" i],[class*="captcha" i],[id*="challenge" i],[name*="otp" i],[id*="otp" i],[autocomplete="one-time-code"],[alt*="captcha" i]';
    if (location.pathname!=='/' || location.search || location.hash || !title ||
        !/^(Roteador Wireless N 300Mbps|300Mbps Wireless N Router)$/i.test(normalized(title.textContent)) ||
        ![u,p,btn,label].every(e=>visible(document,e)) || u.disabled || u.readOnly || p.disabled || p.readOnly ||
        label.parentElement!==btn || !/^(Login|Log In)$/i.test(normalized(label.textContent)) ||
        !(btn.hasAttribute('onclick')||label.hasAttribute('onclick')) ||
        Array.from(document.querySelectorAll(challenge)).some(e=>visible(document,e))) return bad;
    const inputs=Array.from(document.querySelectorAll('input:not([type=hidden]),select,textarea')).filter(e=>visible(document,e));
    if (inputs.length!==2 || !inputs.includes(u)||!inputs.includes(p)) return bad;
    const frames=Array.from(document.querySelectorAll('frame,iframe')).filter(e=>visible(document,e));
    if (frames.length>1 || frames.some(f=>{const d=sameDoc(f,'/qr.htm'); return !d || !d.body || d.querySelector('input,select,textarea,button,iframe,frame,'+challenge);})) return bad;
    if (loginAction.mode==='probe') return {tipo:'login_nativo',modelo:model};
    if (loginAction.mode!=='native' || loginAction.auto || typeof loginAction.usuario!=='string' || typeof loginAction.senha!=='string' || !loginAction.usuario || !loginAction.senha) return bad;
    for(const [el,value] of [[u,loginAction.usuario],[p,loginAction.senha]]) {
      el.value=value;
      el.dispatchEvent(new Event('input',{bubbles:true}));
      el.dispatchEvent(new Event('change',{bubbles:true}));
    }
    // Only the original, user-authorized action; no alternate endpoint.
    label.click();
    return {tipo:'login_enviado',modelo:model};
  }
  const topFrame = unique(document,'frame[name=topFrame],iframe[name=topFrame]');
  const menuFrame = unique(document,'#frame1[name=bottomLeftFrame]');
  const dataFrame = unique(document,'#frame2[name=mainFrame]');
  if (!topFrame && !menuFrame && !dataFrame) return null;
  const top=sameDoc(topFrame,'/frame/top.htm'), menu=sameDoc(menuFrame,'/MenuRpm.htm'), data=sameDoc(dataFrame,'/mainFrame.htm');
  if (!top || !menu || !data || !data.body) return {tipo:'aguarde'};
  if (edit || pending || loginAction) return incompatible('TP_WRITE_REFUSED');
  // A just-created, same-origin frame may still have an empty body after the
  // top-level navigation completed. Wait without opening menus or sending data.
  const topText=normalized(top.body?.innerText || top.body?.textContent);
  if (!topText && !isModel(top)) return {tipo:'aguarde'};
  if (!isModel(top) && !/Número do Modelo TL-WR840N(?:\s|$)/.test(topText)) return incompatible('TP_MODEL');
  const nav=(id,href)=> {const e=unique(menu,id);if(!e || e.tagName!=='A' || e.getAttribute('href')!==href) return false;e.click();return true;};
  const content=normalized(data.body.innerText || data.body.textContent);
  // Explicit inspection only. No form controls are submitted or changed.
  const withScan = typeof scan==='string' && scan.length>0;
  const inspect = withScan && scan.startsWith('acl:');
  const key=Symbol.for('wfl.wr840n.inspection');
  let state=document[key];
  const begin=()=>{
    const record={id:scan,generation,until:Date.now()+30000,phase:81};
    document[key]=record;
    setTimeout(()=>{if(document[key]===record) delete document[key];},30000);
    return record;
  };
  // Only the initial status navigation may replace an active scan. Late
  // evaluations and old expiry callbacks cannot re-open a previous submenu.
  if(withScan && step>=81 && step<=89){
    if(!state && step===81 && generation===undefined)state=begin();
    if(!state || state.id!==scan || state.generation!==generation || state.phase!==step || Date.now()>state.until)
      return incompatible('TP_SCAN_STATE');
  }
  const advance=numero=>{
    if(withScan){state.phase=numero;state.start=Date.now();}
    return {tipo:'passo',numero};
  };
  const aclMenus={'#menu_fw':'#__fwRules.htm','#menu_fwlan':'#__fwLan.htm','#menu_fwrule':'#__fwRules.htm'};
  const openMenu=id=>aclMenus[id] && nav(id,aclMenus[id]);
  const expanded=id=>{
    const link=unique(menu,id);
    return link && typeof link.getClientRects==='function' && visible(menu,link);
  };
  // Record only page counts and shape. A missing pager is never proof of one page.
  // Passive structural hints only. Never inspect scripts, hidden form values,
  // client cells or network responses for totals. A capacity is not a total.
  const tableHints=(tbl,rows)=>{
    const info={rows}, seen=new Map();
    let invalid=false;
    const record=(key,value)=>{
      if(value==null)return;
      if(!/^(?:0|[1-9][0-9]{0,3})$/.test(value) || (key!=='declared' && Number(value)===0)){
        invalid=true;return;
      }
      const n=Number(value);
      if(seen.has(key) && seen.get(key)!==n)invalid=true;
      else seen.set(key,n);
    };
    for(const [key,attr] of [['declared','data-total'],['declared','data-total-count'],
       ['capacity','data-max-entries'],['size','data-page-size'],['index','data-page'],
       ['pageCount','data-total-pages']])record(key,tbl.getAttribute?.(attr));
    // Parse only exact aggregate labels in this table's caption, never arbitrary
    // numeric substrings, and never retain or return the original string.
    const caption=normalized(tbl.caption?.textContent);
    const count=/^(Total|Total de entradas|Máximo de entradas|Maximum entries) *: *([0-9]{1,4})$/i.exec(caption);
    if(count)record(/^total/i.test(count[1])?'declared':'capacity',count[2]);
    const page=/^(?:Página|Page) ([0-9]{1,4}) (?:de|of|\/) ([0-9]{1,4})$/i.exec(caption);
    if(page){record('index',page[1]);record('pageCount',page[2]);}
    for(const [k,v] of seen)info[k]=v;
    if(info.declared<rows || info.capacity<rows || info.size<rows ||
        info.declared>info.capacity || info.index>info.pageCount)invalid=true;
    info.shape=invalid?'conflict':info.pageCount>1 || info.declared>rows?'partial':
      seen.size?'hint':'absent';
    return info;
  };
  const pageEvidence=(doc,tbl,rows)=>{
    const pages=Array.from(doc.querySelectorAll('[aria-current="page"],[role="status"],.pagination,.pager'));
    const hints=pages.map(e=>normalized(e.innerText||e.textContent))
      .map(t=>/^Página ([1-9][0-9]{0,3}) (?:de|\/) ([1-9][0-9]{0,3})$/i.exec(t)).filter(Boolean);
    // Old pages can use plain buttons instead of ARIA navigation. Count
    // structure only, outside the inventory. Never return captions or URLs.
    const controls=Array.from(doc.querySelectorAll('input[type="button"],button,a[rel="prev"],a[rel="next"]'))
      .filter(e=>!tbl.contains?.(e)).slice(0,128);
    let prevCount=0,nextCount=0,disabled=0;
    for(const e of controls){
      const label=normalized(e.tagName==='INPUT'?e.value:e.textContent);
      const rel=e.getAttribute?.('rel');
      const prev=rel==='prev'||/^(?:anterior|voltar página|prev(?:ious)?|[<«]{1,2})$/i.test(label);
      const forward=rel==='next'||/^(?:pr[oó]xim[ao]|seguinte|next|[>»]{1,2})$/i.test(label);
      if(prev)prevCount++;
      if(forward)nextCount++;
      if((prev||forward) && e.disabled===true)disabled++;
    }
    const total=tbl.getAttribute?.('aria-rowcount');
    const next=doc.querySelectorAll('a[rel="next"],button[aria-label="Próxima página"]');
    return {...tableHints(tbl,rows),page:hints.length===1?Number(hints[0][1]):0,pages:hints.length===1?Number(hints[0][2]):0,
      total:/^[0-9]{1,4}$/.test(total)?Number(total):-1,more:next.length>0 || hints.length>1,
      markers:Math.min(128,pages.length),prevCount,nextCount,disabled};
  };
  const report=(acl,matches=0,visibleRules=-1,defaultAllow=false,details={})=>({
    ...state.base,acl,matches,visibleRules,defaultAllow,
    evidence:{stage:step,stop:state.stop||'TP_READ_OK',dhcp:state.dhcpPage,wlan:state.wlanPage,wifiFilter:state.wifiFilter,hosts:state.hostPage,
      uniqueLeases:state.uniqueLeases===true,associated:state.associated?.size??-1,
      visibleHosts:state.hosts?.size??-1,...details}
  });
  // Physical and official BR pages separate the checkbox/header table
  // from the body table. Never mistake the first client row for a header.
  const aclCells=(r,prefix,isHeader)=>{
    const values=Array.from(r.cells,c=>normalized(c.innerText||c.textContent));
    const selector=r.cells[0]?.querySelector?.('input[type=checkbox]');
    if(selector) {
      const id=selector.id||selector.getAttribute?.('id');
      if(values[0]!=='' || (isHeader ? id!=='selAll' : !(new RegExp('^'+prefix+'[0-9]+$')).test(id||''))) return null;
      values.shift();
    }
    return values;
  };
  const aclPolicy=()=>{
    const enabled=unique(data,'#enableFw'), allow=unique(data,'#act_en'), deny=unique(data,'#act_dis');
    if (enabled?.type!=='checkbox' || allow?.type!=='radio' || deny?.type!=='radio' ||
        allow.checked===deny.checked) return null;
    return {state:!enabled.checked?'off':deny.checked?'deny':'allow',defaultAllow:allow.checked};
  };
  // Wireless association is positive evidence only. A DHCP lease alone is not
  // proof of current presence, and a missing WLAN entry says nothing about Ethernet.
  const incomplete=code=>{state.stop=code;return report('unknown');};
  const openAcl=()=>{
    if(!inspect)return state.base;
    // Clicking an expanded parent may collapse the menu on a repeat scan.
    if(expanded('#menu_fwrule')){
      state.ruleRequested=true;
      return openMenu('#menu_fwrule')?advance(84):incomplete('TP_RULE_LINK');
    }
    if(!unique(menu,'#menu_fw'))return Date.now()-state.start<5000 ? {tipo:'aguarde'} : incomplete('TP_ACL_MENU_WAIT');
    return openMenu('#menu_fw')?advance(84):incomplete('TP_ACL_LINK');
  };
  // BR 171225: wlStats renders a separate count before the station rows.
  // Never reuse this number as a DHCP, host, rule or pagination total.
  const stationCount=()=>{
    const tip=unique(data,'#tip');
    if(!tip || !visible(data,tip))return null;
    const label=normalized(tip.innerText||tip.textContent);
    if(label.length>128 || !/^[a-zA-ZÀ-ÿ .:()\-]*(?:0|[1-9]\d{0,2})[a-zA-ZÀ-ÿ .:()\-]*$/.test(label))return null;
    const value=Number(label.match(/\d+/)[0]);
    return value<=511?value:null;
  };
  // Inspect only data properties of the already loaded mainFrame. No getter,
  // ACT_GS request, script parsing, per-entry contents or identifier export.
  const own=(obj,key)=>obj && Object.getOwnPropertyDescriptor(obj,key)?.value;
  const filterCounters=()=>{
    const view=data.defaultView, list=own(view,'wlanFilterList'), wlan=own(view,'wlanObj');
    const sample={};
    if(Array.isArray(list) && !state.previousFilter?.has(list) && list.length<=512){
      let dense=true;
      for(let i=0;i<list.length;i++){
        const item=own(list,String(i));
        if(!item || typeof item!=='object' || Array.isArray(item)){dense=false;break;}
      }
      if(dense)sample.listCount=list.length;
    }
    const name=own(wlan,'name'), stack=own(wlan,'__stack');
    // Matching station labels are a cross-check, never proof of single-SSID
    // operation or permission to change entries on the selected interface.
    if(typeof stack==='string' && stack.trim() && typeof name==='string' &&
        name.length>0 && name.length<=32 && normalized(name)===name && state.sameStationName)
      sample.stationScope=state.sameStationName(name)?'match':'different';
    return sample;
  };
  if(inspect && step===89){
    if(!state.base || !state.filterRequested)return incompatible('TP_SCAN_STATE');
    if(state.filterDone)return openAcl();
    const table=unique(data,'#macTbl'),on=unique(data,'#acl_en'),off=unique(data,'#acl_dis');
    // BR 171225: the visible button offers the inverse action. The two
    // status spans and the separate policy radios must agree independently.
    const enabled=unique(data,'#acl_enabled'),disabled=unique(data,'#acl_disabled');
    const deny=unique(data,'#deny'),allow=unique(data,'#allow');
    const consistent=(e,show)=>visible(data,e)===show && e.classList.contains('nd')===!show;
    const valid=table?.rows && table.rows.length<=513 &&
      [on,off].every(e=>e?.tagName==='INPUT' && e.type==='button') &&
      [enabled,disabled].every(e=>e?.tagName==='SPAN') &&
      [deny,allow].every(e=>e?.tagName==='INPUT' && e.type==='radio' && e.name==='rule' &&
          typeof e.checked==='boolean') && deny.checked!==allow.checked &&
      ((consistent(enabled,true) && consistent(disabled,false) && visible(data,off) && !visible(data,on)) ||
       (consistent(enabled,false) && consistent(disabled,true) && visible(data,on) && !visible(data,off)));
    if(!valid && Date.now()-state.start<1200)return {tipo:'aguarde'};
    if(valid){
      const rows=Array.from(table.rows);
      state.wifiFilter={selection:visible(data,enabled)?'enabled':'disabled',
        policy:deny.checked?'deny':'allow',tableRows:rows.length};
      if(rows.length && Array.from(rows[0].cells).some(c=>c.tagName==='TH') &&
          rows.slice(1).every(row=>row.cells.length>1 && Array.from(row.cells).every(c=>c.tagName==='TD')))
        state.wifiFilter.rows=rows.length-1;
      try{Object.assign(state.wifiFilter,filterCounters());}catch(_){/* unavailable */}
      const sample=JSON.stringify(state.wifiFilter);
      if(state.filterSample!==sample){
        state.filterSample=sample;
        if(Date.now()-state.start<1200)return {tipo:'aguarde'};
        delete state.wifiFilter.listCount;delete state.wifiFilter.stationScope;
      }
    }
    if(!valid)delete state.wifiFilter;
    state.filterDone=true;
    delete state.sameStationName;delete state.previousFilter;
    return openAcl();
  }
  if (withScan && (step===87 || step===88)) {
    if (!state || state.id!==scan || !state.base || Date.now()>state.until) return incompatible('TP_SCAN_STATE');
    const wait=()=>Date.now()-state.start<2000 ? {tipo:'aguarde'} : openAcl();
    if(step===87) {
      if(!unique(menu,'#menu_wlstat')) return wait();
      return nav('#menu_wlstat','#__wlStats.htm') ? advance(88) : openAcl();
    }
    // Start every sample from the DHCP inventory; never retain stale WLAN evidence.
    state.base={...state.base,clientes:state.dhcpClients};
    state.associated=null;state.wlanPage=null;
    const table=unique(data,'#staTbl');
    if(!table || !table.rows || !content.includes('Estatísticas Wireless')) return wait();
    const labels=['ID','Endereço MAC','Status Atual:','Pacotes Recebidos','Pacotes Enviados','SSID'];
    const cells=r=>Array.from(r.cells,c=>normalized(c.innerText||c.textContent));
    const rows=Array.from(table.rows);
    if(rows.length===0 || rows.length>512 || JSON.stringify(cells(rows[0]))!==JSON.stringify(labels)) return openAcl();
    const associated=new Set(), seen=new Set(), stationNames=new Set();
    for(const row of rows.slice(1)) {
      const v=cells(row), mac=(v[1]||'').toUpperCase().replace(/-/g,':');
      if(v.length!==6 || !/^\d+$/.test(v[0]) || !/^(?:[A-F0-9]{2}:){5}[A-F0-9]{2}$/.test(mac) ||
          mac==='00:00:00:00:00:00' || (parseInt(mac.slice(0,2),16)&1) || seen.has(mac)) return openAcl();
      seen.add(mac);
      stationNames.add(v[5]);
      if(v[2]==='Associado') associated.add(mac);
    }
    const stations=stationCount();
    state.wlanPage=pageEvidence(data,table,rows.length-1);
    if(stations!==null){
      state.wlanPage.stations=stations;
      if(stations!==seen.size){
        if(Date.now()-state.start<2000)return {tipo:'aguarde'};
        return openAcl();
      }
    }
    state.associated=associated;
    const matched=state.dhcpClients.map((client,i)=>associated.has(state.leaseOrder[i])
      ? {...client,rede:'Wi-Fi · associado'} : client);
    // A station with no DHCP lease may have a static address; report only the
    // evidence the router actually supplied. Do not invent its name/IP or MAC controls.
    const unlisted=[...associated].filter(mac=>!state.dhcpObserved.has(mac))
      .map(()=>({nome:'Desconhecido',rede:'Wi-Fi · associado',ip:'',regra:-2}));
    state.base={...state.base,clientes:[...matched,...unlisted]};
    const filterLink=unique(menu,'#menu_wlacl')?'#menu_wlacl':'a[href="#__wlAcl.htm"]';
    if(inspect && !state.filterRequested && unique(menu,filterLink)){
      try{
        const prior=own(data.defaultView,'wlanFilterList');
        if(Array.isArray(prior))state.previousFilter=new WeakSet([prior]);
      }catch(_){return openAcl();}
      if(!nav(filterLink,'#__wlAcl.htm')){delete state.previousFilter;return openAcl();}
      if(stations===seen.size && associated.size>0 && stationNames.size===1 && !stationNames.has(''))
        state.sameStationName=name=>stationNames.has(name);
      state.filterRequested=true;
      return advance(89);
    }
    return openAcl();
  }
  if (inspect && step>=84 && step<=86) {
    if (!state || state.id!==scan || !state.base || Date.now()>state.until) return incompatible('TP_SCAN_STATE');
    const wait=code=>{
      state.hostSample=null;
      return Date.now()-state.start<5000 ? {tipo:'aguarde'} : incomplete(code);
    };
    if(data.readyState && data.readyState!=='complete')return wait('TP_FRAME_LOADING');
    if (step===84) {
      const policy=aclPolicy();
      if(!policy){
        if(!state.ruleRequested && expanded('#menu_fwrule') && Date.now()-state.start>=700){
          state.ruleRequested=true;
          if(!openMenu('#menu_fwrule'))return incomplete('TP_RULE_LINK');
        }
        return wait('TP_POLICY_WAIT');
      }
      if(policy.state==='deny') return report('deny');
      // Disabled does not mean empty. Read the visible saved host and rule
      // inventories even when the global switch is off. Never submit anything.
      if (!unique(menu,'#menu_fwlan')) return wait('TP_HOST_MENU_WAIT');
      state.policy=policy;
      return openMenu('#menu_fwlan') ? advance(85) : incomplete('TP_HOST_LINK');
    }
    const hosts=step===85;
    const tbl=unique(data,hosts?'#lantbl':'#fwtbl');
    if (!tbl || !tbl.rows) return wait(hosts?'TP_HOST_TABLE_WAIT':'TP_RULE_TABLE_WAIT');
    if (tbl.rows.length>256) return incomplete('TP_TABLE_LIMIT');
    const labels=hosts ? ['Descrição','Info sobre Endereço','Editar'] :
      ['Descrição','Host LAN','Alvo','Horário','Regra','Status','Editar'];
    const prefix=hosts?'lanid':'fwid';
    const allRows=Array.from(data.querySelectorAll('tr'));
    const headings=allRows.filter(r=>JSON.stringify(aclCells(r,prefix,true))===JSON.stringify(labels));
    if(headings.length!==1) return wait(hosts?'TP_HOST_HEADER_WAIT':'TP_RULE_HEADER_WAIT');
    const rows=Array.from(tbl.rows).filter(r=>r!==headings[0]).map(r=>aclCells(r,prefix,false));
    const names=new Set(), targets=new Set();
    for(const row of rows) {
      if (!row || row.length!==labels.length || !row[0] || names.has(row[0])) return incomplete('TP_AMBIGUOUS_ROW');
      names.add(row[0]);
      const addr=hosts ? row[1].toUpperCase().replace(/-/g,':') : state.hosts.get(row[1]);
      if (!addr || !/^(?:[A-F0-9]{2}:){5}[A-F0-9]{2}$/.test(addr) ||
          addr==='00:00:00:00:00:00' || (parseInt(addr,16)&1) || targets.has(addr)) return incomplete('TP_AMBIGUOUS_TARGET');
      targets.add(addr);
    }
    if (hosts) {
      if(!unique(menu,'#menu_fwrule'))return wait('TP_RULE_MENU_WAIT');
      // Headers often arrive before the body. Never navigate away from
      // hosts on the first empty render or while rows are still changing.
      const page=pageEvidence(data,tbl,rows.length);
      const sample=JSON.stringify([page,rows]);
      if(state.hostSample!==sample){
        state.hostSample=sample;
        return Date.now()-state.start<5000 ? {tipo:'aguarde'} : incomplete('TP_HOST_UNSTABLE');
      }
      state.hostSample=null;
      state.hostPage={...page,filtered:true};
      state.hosts=new Map(Array.from(names,(name,i)=>[name,rows[i][1].toUpperCase().replace(/-/g,':')]));
      return openMenu('#menu_fwrule') ? advance(86) : incomplete('TP_RULE_LINK');
    }
    const current=aclPolicy();
    if(!current)return wait('TP_RULE_POLICY_WAIT');
    if(!state.policy || current.state!==state.policy.state ||
        current.defaultAllow!==state.policy.defaultAllow) return incomplete('TP_POLICY_CHANGED');
    state.stop=null;
    // Counts refer to visible rows only. They are NOT proof that pagination,
    // rule shape, all hosts, or actual network enforcement were validated.
    // A matching label is only a candidate. Neither ownership nor direction
    // nor protocol can be inferred from the eight visible cells.
    const candidates=rows.filter(r=>{
      const addr=state.hosts.get(r[1]),expected='WL-'+addr.replace(/:/g,'');
      return r[0]===expected && r[1]===expected && r[2]==='Qualquer Host' &&
        r[3]==='Qualquer Horário' && r[4]==='Negar' && ['Habilitado','Desabilitado'].includes(r[5]) &&
        state.associated?.has(addr) && state.leases.has(addr);
    });
    return report(current.state,[...targets].filter(addr=>state.leases.has(addr)).length,rows.length,current.defaultAllow,
      {rules:{...pageEvidence(data,tbl,rows.length),filtered:true},candidateCount:candidates.length,
       candidates:state.leaseOrder.map(addr=>candidates.some(r=>state.hosts.get(r[1])===addr))});
  }
  if (step!==81 && step!==82 && step!==83) {
    if(withScan && step===10){
      if(state && Number.isInteger(state.generation) &&
          (!Number.isInteger(generation) || generation<state.generation ||
          (generation===state.generation && state.id!==scan)))return incompatible('TP_SCAN_STATE');
      if(!state || state.id!==scan)state=begin();
    }
    if (!unique(menu,'#menu_status')) return {tipo:'aguarde'};
    return nav('#menu_status','#__status.htm') ? {tipo:'passo',numero:81} : incompatible('TP_STATUS_LINK');
  }
  if (step===81) {
    const exact=(label,value)=>{
      const fields=content.split(label);
      return fields.length===2 && (fields[1]===value || fields[1].startsWith(value+' '));
    };
    const verified=exact('Versão de Firmware: ',firmware) &&
      exact('Versão de Hardware: ',hardware) && exact('Modo de Operação: ','Roteador');
    if (!verified) {
      const labels=['Versão de Firmware:','Versão de Hardware:','Modo de Operação:'];
      return labels.every(label=>content.includes(label)) ? incompatible('TP_FIRMWARE') : {tipo:'aguarde'};
    }
    if (!unique(menu,'#menu_dhcp')) return {tipo:'aguarde'};
    return nav('#menu_dhcp','#__dhcp.htm') ? advance(82) : incompatible('TP_DHCP_LINK');
  }
  if (step===82) {
    const link=unique(menu,'#menu_dhcpclient');
    if (!link) return {tipo:'aguarde'};
    return nav('#menu_dhcpclient','#__dhcpClient.htm') ? advance(83) : incompatible('TP_DHCP_CLIENT_LINK');
  }
  const table=unique(data,'#hostTbl');
  if(!table || !content.includes('Lista de Clientes DHCP')) return {tipo:'aguarde'};
  const header=['ID','Nome de Cliente','Endereço MAC','IP Atribuído','Tempo Conectado'];
  const cells=r=>Array.from(r.cells).map(c=>normalized(c.innerText||c.textContent));
  const headers=Array.from(data.querySelectorAll('tr')).filter(r=>JSON.stringify(cells(r))===JSON.stringify(header));
  if(headers.length!==1 || table.rows.length>512) return incompatible('TP_DHCP_HEADER');
  const result=[], seen=new Set(), duplicated=new Set();
  for(const row of Array.from(table.rows)) {
    const v=cells(row);
    if(JSON.stringify(v)===JSON.stringify(header)) continue;
    if(v.length!==5 || !/^\d+$/.test(v[0])) return incompatible('TP_DHCP_ROW');
    const mac=v[2].toUpperCase().replace(/-/g,':');
    const ip=v[3];
    if(!/^(?:[A-F0-9]{2}:){5}[A-F0-9]{2}$/.test(mac) || mac==='00:00:00:00:00:00' || (parseInt(mac.slice(0,2),16)&1) ||
      !/^(?:\d{1,3}\.){3}\d{1,3}$/.test(ip) || ip.split('.').some(n=>Number(n)>255)) continue;
    if(seen.has(mac)){duplicated.add(mac);continue;}
    seen.add(mac);
    const nome=v[1] && v[1].length<=128 && !/[\x00-\x1f\x7f]/.test(v[1]) && !/^(unknown|desconhecido|--|n\/a)$/i.test(v[1]) ? v[1] : 'Desconhecido';
    result.push({nome,rede:'DHCP · presença não confirmada',ip,regra:-2,mac});
  }
  const clients=result.filter(x=>!duplicated.has(x.mac)).map(({mac,...x})=>x);
  const base={tipo:'tplink_lista',identidadeConfirmada:true,modelo:model,hardware,firmware,clientes:clients,parcial:true};
  if (!withScan) return base;
  if (!state || state.id!==scan || Date.now()>state.until) return incompatible('TP_SCAN_STATE');
  state.base=base;
  state.dhcpPage=pageEvidence(data,table,Array.from(table.rows).filter(r=>r!==headers[0]).length);
  state.uniqueLeases=seen.size===result.length && result.length===Array.from(table.rows).filter(r=>JSON.stringify(cells(r))!==JSON.stringify(header)).length &&
    duplicated.size===0 && new Set(result.map(x=>x.ip)).size===result.length;
  state.dhcpClients=clients;
  state.dhcpObserved=new Set(seen);
  state.leaseOrder=result.filter(x=>!duplicated.has(x.mac)).map(x=>x.mac);
  state.leases=new Set(state.leaseOrder);
  return nav('#menu_wl','#__wlBasic.htm') ? advance(87) : openAcl();
})