'use strict';
// Narrow WebView form transport, verified in a local DOM fixture. The parent
// must provide a fresh scope lease and explicit single-operation authorization.
// It has no global-policy setter and never selects or deletes foreign rules.
const {hostForm,ruleForm,staged}=require('./tplink_acl_forms.js');
const {mac,ownName,model,firmware}=require('./tplink_acl_contract.js');
const norm=s=>String(s??'').replace(/\s+/g,' ').trim();
const visible=e=>!!e&&e.getClientRects().length>0&&e.ownerDocument.defaultView.getComputedStyle(e).visibility==='visible';
const one=(doc,selector)=>{const nodes=doc.querySelectorAll(selector);return nodes.length===1?nodes[0]:null;};
const hostIds=['mode','entryName','macAddr','ipStart','ipEnd','portStart','portEnd','saveBtn'];
const ruleIds=['ruleName','internalHostRef','externalHostRef','scheduleRef','action','enable','direction','protocol','saveBtn'];
function describe(doc,ids){
 const out=[];
 for(const id of ids){for(const e of doc.querySelectorAll('#'+id)){
  out.push({id,tag:e.tagName,type:e.type,max:e.maxLength,visible:visible(e),disabled:e.disabled,readOnly:e.readOnly,value:e.value,
     ...(e.tagName==='SELECT'?{options:Array.from(e.options,o=>({label:norm(o.textContent),value:o.value}))}:{})});
 }}
 return out;
}
function transport(scopeProvider){
 const receipts=new WeakMap();
 const current=(doc,request)=>{
   const lease=scopeProvider();
   const target=mac(request.target),controller=mac(lease?.controller);
   if (!lease||!target||!controller||target===controller||request.name!==ownName(target)||
       lease.identityConfirmed!==true||lease.hardware!==model||lease.firmware!==firmware||lease.mode!=='Roteador'||
       request.route!==lease.route||request.session!==lease.session||request.origin!==lease.origin||
       doc.location.origin!==lease.origin||doc.location.pathname!=='/mainFrame.htm'||doc.location.search||
       lease.aclComplete!==true||lease.defaultAllow!==true||lease.independentControlVerified!==true||
       !Array.isArray(lease.authorizedTargets)||lease.authorizedTargets.filter(v=>mac(v)===target).length!==1||
       request.explicitIntent!==true||lease.challenge!==request.challenge||
       (lease.globalEnabled!==true&&lease.globalEnabled!==false))
       throw Error('scope-unverified');
   return lease;
 };
 const fieldSet=(doc,id,value)=>{
   const e=one(doc,'#'+id);
   if(!e||!visible(e)||e.disabled||e.readOnly)throw Error('field-unavailable');
   e.value=value;
   const E=doc.defaultView.Event;
   e.dispatchEvent(new E('input',{bubbles:true}));
   e.dispatchEvent(new E('change',{bubbles:true}));
   if(e.value!==value)throw Error('field-rejected');
 };
 const parse=(doc,request)=>{
   if(request.kind==='create-host')return [hostIds,hostForm(describe(doc,hostIds),request)];
   if(request.kind==='create-rule-disabled')return [ruleIds,ruleForm(describe(doc,ruleIds),request)];
   throw Error('unsupported-operation');
 };
 function prepare(doc,request){
   try{
    const lease=current(doc,request);
    if(lease.globalEnabled!==false && lease.globalEnabled!==true)throw Error('policy');
    if(request.kind==='create-host' && lease.targetHostExists!==false)throw Error('host-already-exists');
    if(request.kind==='create-rule-disabled' && (lease.targetHostExists!==true||lease.ownedRuleExists!==false||lease.foreignOverlap!==false))
       throw Error('inventory-unverified');
    let [ids,plan]=parse(doc,request);
    if(!plan.ok)throw Error('form-unverified');
    if(plan.stage==='select-mac'){
      fieldSet(doc,'mode','1');
      [ids,plan]=parse(doc,request);
      if(!plan.ok||plan.stage!=='fill-host')throw Error('mac-form-unverified');
    }
    for(const [id,value] of Object.entries(plan.values))fieldSet(doc,id,value);
    if(!staged(describe(doc,ids),plan))throw Error('staging-unverified');
    const receipt=Object.freeze({});
    receipts.set(receipt,{doc,request:Object.freeze({...request}),ids,plan,globalEnabled:lease.globalEnabled,created:Date.now()});
    return {ok:true,receipt};
   }catch(_){return {ok:false,reason:'preparation-refused'};}
 }
 // Toggle only a matching row already read in full by the parent (host, rule,
 // destination, schedule, direction, protocol, owner and current status).
 function toggleParts(doc,request,lease,selected){
   const rule=lease.ownedRule,target=mac(request.target),enable=request.kind==='enable-owned';
   if(!['enable-owned','disable-owned'].includes(request.kind)||
     !rule||rule.name!==request.name||mac(rule.hostMac)!==target||rule.ownershipConfirmed!==true||
     rule.hostKind!=='single-mac'||rule.action!=='deny'||rule.destination!=='any'||rule.schedule!=='always'||
     rule.protocol!=='all'||rule.direction!=='internet-outbound'||rule.enabled!==!enable||
     lease.foreignOverlap!==false||(!lease.globalEnabled&&enable&&lease.activationApproved!==true))
      throw Error('rule-unverified');
   const table=one(doc,'#fwtbl');
   if(!table||!table.rows||table.rows.length>256)throw Error('rule-table');
   const matches=Array.from(table.rows).filter(r=>r.cells.length===8&&norm(r.cells[1].innerText||r.cells[1].textContent)===request.name);
   if(matches.length!==1)throw Error('ambiguous-rule');
   const row=matches[0];
   if(rule.hostName && norm(row.cells[2].innerText||row.cells[2].textContent)!==rule.hostName)throw Error('host-changed');
   if(norm(row.cells[3].innerText||row.cells[3].textContent)!=='Qualquer Host'||
      norm(row.cells[4].innerText||row.cells[4].textContent)!=='Qualquer Horário')throw Error('scope-changed');
   if(norm(row.cells[5].innerText||row.cells[5].textContent)!=='Negar'||
      norm(row.cells[6].innerText||row.cells[6].textContent)!==(rule.enabled?'Habilitado':'Desabilitado'))throw Error('row-state');
   const checkbox=one(row,'input[type=checkbox]');
   const controls=Array.from(table.querySelectorAll('input[type=checkbox]'));
   if(!checkbox||!/^fwid\d+$/.test(checkbox.id)||one(doc,'#'+checkbox.id)!==checkbox||!visible(checkbox)||checkbox.disabled||
      checkbox.checked!==selected||controls.some(c=>c!==checkbox&&c.checked))throw Error('selection');
   const all=one(doc,'input#selAll[type=checkbox]');
   if(!all||all.checked)throw Error('select-all');
   const buttonLabel=enable?'Habilitar Selecionado':'Desabilitar Selecionado';
   const buttons=Array.from(doc.querySelectorAll('input[type=button],button[type=button]')).filter(b=>norm(b.value||b.textContent)===buttonLabel);
   if(buttons.length!==1||!visible(buttons[0])||buttons[0].disabled)throw Error('toggle-button');
   return {checkbox,button:buttons[0],table};
 }
 function prepareToggle(doc,request){
   try {
      const lease=current(doc,request),parts=toggleParts(doc,request,lease,false);
      // Leave selection untouched if navigation or cancellation interrupts preparation.
      const receipt=Object.freeze({});
      receipts.set(receipt,{doc,request:Object.freeze({...request}),toggle:true,parts,markup:parts.table.outerHTML,globalEnabled:lease.globalEnabled,created:Date.now()});
      return {ok:true,receipt};
   }catch(_){return {ok:false,reason:'toggle-refused'};}
 }
 function commit(receipt){
   const p=receipts.get(receipt);if(!p)return {ok:false,reason:'unknown-or-used-receipt'};
   receipts.delete(receipt); // consume before any side effect
   try{
      const lease=current(p.doc,p.request);
      if(Date.now()-p.created>3000||lease.globalEnabled!==p.globalEnabled||
         (p.request.kind==='create-host'&&lease.targetHostExists!==false)||
         (p.request.kind==='create-rule-disabled'&&(lease.targetHostExists!==true||lease.ownedRuleExists!==false||lease.foreignOverlap!==false)))
        throw Error('inventory-changed');
      if(p.toggle){
        const parts=toggleParts(p.doc,p.request,lease,false);
        if(parts.checkbox!==p.parts.checkbox || parts.button!==p.parts.button || parts.table.outerHTML!==p.markup)throw Error("table-changed");
        parts.checkbox.checked=true;
        try { toggleParts(p.doc,p.request,lease,true).button.click(); }
        finally { parts.checkbox.checked=false; }
        return {ok:true,readbackRequired:true};
      }
      const [ids,now]=parse(p.doc,p.request);
      if(!now.ok||JSON.stringify(now.values)!==JSON.stringify(p.plan.values)||
           !staged(describe(p.doc,ids),p.plan))throw Error('form-changed');
      const button=one(p.doc,'input#saveBtn[type=button]');
      if(!button||!visible(button)||button.disabled||norm(button.value)!=='Salvar')throw Error('save-unverified');
      // Only the vendor's exact Save button; never a guessed HTTP endpoint.
      // The caller must independently re-read before continuing this transaction.
      button.click();
      return {ok:true,readbackRequired:true};
   }catch(_){return {ok:false,reason:'commit-refused'};}
 }
 return {prepare,prepareToggle,commit};
}
module.exports={transport,describe};
