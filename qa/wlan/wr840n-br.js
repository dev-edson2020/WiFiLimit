'use strict';
// Review-only integration for the authenticated UI. Do not infer state option
// encoding, ownership, row IDs or save behavior from the Internet ACL editor.
function matches(s){
  return s?.hardware==='TL-WR840N v6 00000006' &&
    s.firmware==='0.9.1 3.16 v004c.0 Build 171225 Rel.78450n' && s.operation==='Roteador';
}
function sameRadio(s){
  return matches(s) && s.band==='2.4GHz' && s.singleSSID===true &&
    typeof s.radio==='string' && !!s.radio.trim() &&
    s.radio===s.listStack && s.radio===s.editorStack;
}
function decode(value){
  if(value==='1')return true;
  if(value==='2')return false;
  throw new Error('unknown-state');
}
function editorStatus(doc,context,row){
  if(!sameRadio(context)||context.authenticated!==true||context.singleSSID!==true||
      !row || !context.ssid || row.ssid!==context.ssid || !context.origin ||
      doc?.location?.origin!==context.origin || doc.location.pathname!=='/mainFrame.htm' ||
      doc.location.search || doc.location.hash || doc.readyState!=='complete')return 'wrong-context';
  const one=id=>{
    const nodes=doc.querySelectorAll('[id="'+id+'"]');
    return nodes.length===1?nodes[0]:null;
  };
  const address=one('MAC'),desc=one('desc'),state=one('state');
  const hosts=doc.querySelectorAll('[id="hostSSID"]');
  if(address?.type!=='text'||desc?.type!=='text'||state?.type!=='select-one'||
      state.disabled || state.options.length!==2 || state.selectedIndex<0 ||
      hosts.length>1 || (hosts.length && (hosts[0].tagName!=='SELECT' ||
         hosts[0].getClientRects().length>0)))return 'ambiguous-editor';
  if(address.value.toUpperCase().replace(/-/g,':')!==row.mac ||
     desc.value!==row.description)return 'wrong-entry';
  if(Array.from(state.options).some(o=>o.disabled) ||
     Array.from(state.options,o=>o.value).sort().join(',')!=='1,2')return 'encoding-unverified';
  return decode(state.value)===row.enabled?'state-matched':'state-mismatch';
}
// No allowlisted physical writer. Nothing supplied by a page can change this.
const adapter=Object.freeze({matches,permitted:()=>false});
module.exports={adapter,editorStatus,sameRadio,decode};
