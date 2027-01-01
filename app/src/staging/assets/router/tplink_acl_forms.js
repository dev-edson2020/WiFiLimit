'use strict';
// Form shapes inspected in the official TL-WR840N BR V6 emulator.
// No network calls, no clicks, no configuration submission. Values stay local.
const {mac,ownName}=require('./tplink_acl_contract.js');
const reject=reason=>({ok:false,reason});
const text=v=>String(v??'').replace(/\s+/g,' ').trim();
const one=(fields,id)=>Array.isArray(fields)&&fields.filter(f=>f.id===id).length===1?fields.find(f=>f.id===id):null;
function input(fields,id,max,visible=true){
 const f=one(fields,id);
 return !!f&&f.tag==='INPUT'&&f.type==='text'&&f.max===max&&f.visible===visible&&f.disabled!==true&&f.readOnly!==true;
}
function save(fields){
 const f=one(fields,'saveBtn');
 return !!f&&f.tag==='INPUT'&&f.type==='button'&&f.visible===true&&f.disabled!==true;
}
function select(fields,id,required,exact=false){
 const f=one(fields,id);
 if(!f||f.tag!=='SELECT'||f.type!=='select-one'||f.visible!==true||f.disabled===true||!Array.isArray(f.options))return false;
 const pairs=f.options.map(o=>[text(o.label),String(o.value)]);
 if(exact&&pairs.length!==required.length)return false;
 if(new Set(pairs.map(o=>o[0])).size!==pairs.length||new Set(pairs.map(o=>o[1])).size!==pairs.length)return false;
 return required.every(([label,value])=>pairs.filter(o=>o[0]===label&&o[1]===value).length===1);
}
function hostForm(fields,request){
 const target=mac(request?.target);
 if(!target||request?.name!==ownName(target)||!input(fields,'entryName',15)||!save(fields)||
      !select(fields,'mode',[['Endereço IP','0'],['Endereço MAC','1']],true)||
      !one(fields,'macAddr')||one(fields,'macAddr').tag!=='INPUT'||one(fields,'macAddr').max!==17)return reject('host-form-unverified');
 const mode=one(fields,'mode');
 if(mode.value!=='1')return {ok:true,stage:'select-mac',values:{mode:'1'}};
 if(!input(fields,'macAddr',17) || ['ipStart','ipEnd','portStart','portEnd'].some(id=>one(fields,id)?.visible!==false))
     return reject('mac-form-unverified');
 return {ok:true,stage:'fill-host',values:{entryName:request.name,macAddr:target}};
}
function ruleForm(fields,request){
 const target=mac(request?.target),host=String(request?.hostName??'');
 if(!target||request?.name!==ownName(target)||host.length<1||host.length>15||
       request.hostMac!==target||request.hostVerified!==true||request.directionVerified!==true||
       !['0','1'].includes(request.directionValue)) return reject('rule-target-or-direction-unverified');
 const internal=one(fields,'internalHostRef');
 const hostOptions=internal?.options?.filter(o=>text(o.label)===host&&(/^\d+:/.test(String(o.value))&&String(o.value).slice(String(o.value).indexOf(':')+1)===host))??[];
 if(hostOptions.length!==1||!input(fields,'ruleName',15)||!save(fields)||
      !select(fields,'internalHostRef',[['Qualquer Host','any:any'],[host,String(hostOptions[0].value)]])||
      !select(fields,'externalHostRef',[['Qualquer Host','any:any']])||
      !select(fields,'scheduleRef',[['Qualquer Horário','any']])||
      !select(fields,'action',[['Negar','1'],['Permitir','0']],true)||
      !select(fields,'enable',[['Habilitado','1'],['Desabilitado','0']],true)||
      !select(fields,'direction',[['Interno','0'],['Externo','1']],true)||
      !select(fields,'protocol',[['Tudo','3'],['TCP','0'],['UDP','1'],['ICMP','2']],true))
     return reject('rule-form-unverified');
 return {ok:true,stage:'fill-disabled-rule',values:{ruleName:request.name,internalHostRef:String(hostOptions[0].value),
      externalHostRef:'any:any',scheduleRef:'any',action:'1',enable:'0',direction:request.directionValue,protocol:'3'}};
}
// Even after staging, validate all intended field values before Save is ever considered.
function staged(fields,plan){
 return plan?.ok===true&&plan.stage!=='select-mac'&&Object.entries(plan.values).every(([id,value])=>one(fields,id)?.value===value);
}
module.exports={hostForm,ruleForm,staged};
