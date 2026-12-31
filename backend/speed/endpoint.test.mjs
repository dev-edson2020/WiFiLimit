import {test} from 'node:test';
import assert from 'node:assert/strict';
import https from 'node:https';
import {once} from 'node:events';
import {randomBytes} from 'node:crypto';
import {ephemeral} from './lab.mjs';
import {endpoint} from './endpoint.mjs';
const tls=ephemeral();
for(const cap of ['originCap','globalCap','byteCap']) test(cap,async()=>{
  const server=endpoint(tls,{[cap]:cap==='byteCap'?1310720:5});
  server.listen(0,'127.0.0.1'); await once(server,'listening');
  try {
    const send=(path,data)=>new Promise((resolve,reject)=>{
      const r=https.request({host:'127.0.0.1',port:server.address().port,ca:tls.cert,path,
        method:data?'POST':'GET',headers:data?{'Content-Length':data.length}:{}},res=>{
        assert.match(res.headers['cache-control'],/no-store/);
        assert.equal(res.headers['content-encoding'],undefined);
        let n=0;res.on('data',c=>n+=c.length);res.on('end',()=>resolve([res.statusCode,n]));
      });r.on('error',reject);r.end(data);
    });
    assert.deepEqual(await send('/ping'),[204,0]);
    assert.deepEqual(await send('/download'),[200,1048576]);
    assert.deepEqual(await send('/upload',randomBytes(262144)),[204,0]);
    assert.deepEqual(await send('/upload',Buffer.alloc(1)),[413,0]);
    assert.deepEqual(await send('/unknown'),[404,0]);
    assert.deepEqual(await send('/download'),[429,0]);
  } finally {server.close()}
});
