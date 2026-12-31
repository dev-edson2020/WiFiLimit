import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const rows=fs.readFileSync(new URL('catalog.jsonl',import.meta.url),'utf8').trim().split('\n').map(s=>JSON.parse(s));
const identity=x=>JSON.stringify([x.family,x.model,x.revision,x.build,x.region,x.mode]);
const hosts={'TP-Link':'emulator.tp-link.com',Mercusys:'www.mercusys.com',Tenda:'static.tenda.com.cn',Cudy:'support.cudy.com'};
test('Distinct catalogue identities and allowlisted demo destinations',()=>{
 assert.equal(rows.length,new Set(rows.map(identity)).size);
 for(const x of rows){
   assert.equal(new URL(x.url).origin,'https://'+hosts[x.family]);
   assert.ok(x.model);
 }
});

// Evidence classifier in tests only. No transport and no mutable commercial state.
function review(expected,x){
 const result=status=>({status,canWrite:false});
 if(!x.session)return result('reauthenticate');
 if(identity(x)!==identity(expected))return result('mismatch');
 if(x.mode==='AP')return result('ap');
 if(!x.parental)return result('no-evidence');
 if(!x.revision||!x.build||x.warning)return result('incomplete');
 if(!x.confirmed||x.readback!==x.target||x.version!==x.observed)return result('pending');
 return result('fixture-only');
}
for(const family of Object.keys(hosts)){
 test(family+' | identity, session, absent feature, ambiguous readback and recovery',()=>{
   for(const row of rows.filter(r=>r.family===family)){
     const sample={...row,session:true,parental:true,target:'child',readback:'child',version:2,observed:2,confirmed:true};
     const check=(change,status)=>assert.deepEqual(review(row,{...sample,...change}),{status,canWrite:false});
     check({session:false},'reauthenticate');
     for(const k of ['family','model','revision','build','region','mode'])check({[k]:'different'},'mismatch');
     if(row.mode==='AP'){check({},'ap');continue}
     check({parental:false},'no-evidence');
     if(!row.revision||!row.build||row.warning){check({},'incomplete');continue}
     check({confirmed:false},'pending');
     check({readback:'adult'},'pending');
     check({observed:1},'pending');
     check({},'fixture-only');
   }
 });
}
test('Unknown firmware and AP cannot inherit router menus from a shared product name',()=>{
 for(const model of ['Archer C64','Archer C80','MR30G','MR50G','AC10']){
   const list=rows.filter(x=>x.model===model && x.build);
   assert.ok(list.some(x=>x.mode==='AP')&&list.some(x=>x.mode==='ROUTER'));
 }
});

test('Every distinct public URL has exactly one evidence row and a supported classification',()=>{
 const facts=fs.readFileSync(new URL('observations.jsonl',import.meta.url),'utf8').trim().split('\n').map(s=>JSON.parse(s));
 const seen=new Set();
 for(const item of facts){
   const x=rows[item.id];
   assert.equal(x.model,item.model);
   assert.equal(x.family,item.family);
   assert.equal(seen.has(x.url),false);
   seen.add(x.url);
   const tags=item.checks.flatMap(c=>c.steps.flatMap(s=>s[1]));
   const local=item.local && !item.local.startsWith('Sem conteúdo');
   const flow=item.checks.some(c=>c.steps.some(([action,list],i)=>i>0&&/parental|controle dos pais/i.test(action)&&
     list.some(k=>['clients','schedule','profile','paused'].includes(k)&&!c.steps[i-1][1].includes(k))));
   assert.equal(item.stage,flow||item.local?.includes('grupos, períodos')?'flow':tags.length||local?'gui':'inconclusive');
 }
 assert.equal(seen.size,new Set(rows.map(x=>x.url)).size);
});
