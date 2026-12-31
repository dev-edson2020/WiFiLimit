import test from 'node:test';
import assert from 'node:assert/strict';

// Read-only mock. No link to Play, preferences, router or VPN.
function access({purchase,verified,configured,optIn,start,now,trustedClock}) {
  const paid=verified===true && purchase==='purchased';
  const trial=trustedClock===true && configured===true && optIn===true &&
    Number.isSafeInteger(start) && start>=0 && Number.isSafeInteger(now) &&
    now>=start && now-start<168*3600000;
  return {tier:paid?'PRO':trial?'trial':'Free',basic:['discover','block','release']};
}
test('168h only after opt-in and setup, fail closed on clock rollback or offline uncertainty',()=>{
  const f=Object.freeze({configured:true,optIn:true,start:10,now:10+168*3600000-1,trustedClock:true});
  assert.equal(access(f).tier,'trial');
  for(const change of [{configured:false},{optIn:false},{now:9},{now:f.now+1},{trustedClock:false}]){
    assert.deepEqual(access({...f,...change}),{tier:'Free',basic:['discover','block','release']});
  }
});
test('Pending, refunded and unverified cannot unlock PRO. Restore requires verification',()=>{
  for(const [purchase,verified,tier] of [['pending',true,'Free'],['refunded',true,'Free'],['purchased',false,'Free'],['purchased',true,'PRO']]){
    assert.equal(access({purchase,verified}).tier,tier);
  }
});
