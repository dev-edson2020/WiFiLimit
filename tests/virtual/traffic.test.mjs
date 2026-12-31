import test from 'node:test';
import assert from 'node:assert/strict';
import {createServer} from 'node:http';
import {once} from 'node:events';

async function listen(t,handler){
  const server=createServer(handler).listen(0,'127.0.0.1');
  await once(server,'listening');
  const stop=()=>{server.closeAllConnections();server.close()};
  t.after(stop);
  return {url:'http://127.0.0.1:'+server.address().port, stop};
}
test('Two loopback lanes, selective denial, release, stale revision, unknown, reset and outage',async t=>{
  let delivered=0,revision=1;
  const target=await listen(t,(_,res)=>res.end('delivered-'+(++delivered)));
  const policy=new Map([['adult',true],['child',true]]);
  function change(key,allowed,expected){
    if(key!=='child'||revision!==expected)return false;
    policy.set(key,allowed);
    revision++;
    return true;
  }
  async function lane(key){
    const gateway=await listen(t,async(req,res)=>{
      if(req.method!=='GET'||req.url!=='/'||policy.get(key)!==true){
        res.writeHead(403);return res.end();
      }
      try{
        const r=await fetch(target.url,{signal:AbortSignal.timeout(1000)});
        res.end(await r.text());
      }catch{res.writeHead(503);res.end()}
    });
    return async()=>{
      const r=await fetch(gateway.url,{headers:{'X-Client':'adult'},signal:AbortSignal.timeout(2000)});
      return [r.status,await r.text()];
    };
  }
  const adult=await lane('adult'),child=await lane('child'),unknown=await lane('unknown');
  assert.deepEqual(await child(),[200,'delivered-1']);
  assert.equal(change('adult',false,1),false);
  assert.equal(change('child',false,1),true);
  assert.equal(change('child',true,1),false);
  assert.deepEqual(await child(),[403,'']);
  assert.deepEqual(await unknown(),[403,'']);
  assert.deepEqual(await adult(),[200,'delivered-2']);
  assert.equal(change('child',true,2),true);
  assert.deepEqual(await child(),[200,'delivered-3']);
  assert.equal(change('child',false,3),true);
  policy.clear();
  assert.deepEqual(await child(),[403,'']);
  assert.equal(delivered,3);
  policy.set('adult',true);
  target.stop();
  assert.deepEqual(await adult(),[503,'']);
});
