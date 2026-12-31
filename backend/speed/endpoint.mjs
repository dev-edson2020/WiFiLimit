import {createServer} from 'node:https';
import {randomBytes,createHmac} from 'node:crypto';

// Single process lab endpoint. Do not expose via a proxy without a shared hard quota.
export function endpoint(tls,{originCap=10,globalCap=100,byteCap=16*1024*1024}={}) {
  const download=1024*1024, upload=256*1024;
  let reset=0, requests=0, bytes=0, salt;
  const origins=new Map();
  const server=createServer({...tls,minVersion:'TLSv1.2',maxHeaderSize:4096,requestTimeout:5000,headersTimeout:4000},(req,res)=>{
    res.setHeader('Cache-Control','no-store, no-transform');
    res.setHeader('Connection','close');
    const finish=(status,data)=>{res.writeHead(status);res.end(data)};
    const timer=setTimeout(()=>req.destroy(),5000);
    res.on('close',()=>clearTimeout(timer));
    if (Date.now()>=reset) {
      reset=Date.now()+60000;requests=0;bytes=0;salt=randomBytes(32);origins.clear();
    }
    if (++requests>globalCap) return finish(429);
    const origin=createHmac('sha256',salt).update(req.socket.remoteAddress).digest('hex');
    const count=(origins.get(origin)||0)+1;
    origins.set(origin,count);
    if(count>originCap) return finish(429);
    const route=req.method+' '+req.url;
    if(!['GET /ping','GET /download','POST /upload'].includes(route))return finish(404);
    const size=route==='POST /upload'?upload:0;
    if(req.headers['transfer-encoding']||req.headers['content-encoding']||
       Number(req.headers['content-length']||0)!==size)return finish(413);
    bytes+=route==='GET /download'?download:size;
    if(bytes>byteCap)return finish(429);
    if(route==='GET /ping')return finish(204);
    if(route==='GET /download'){
      res.setHeader('Content-Type','application/octet-stream');
      res.setHeader('Content-Length',download);
      return finish(200,randomBytes(download));
    }
    let received=0;
    req.on('data',chunk=>{received+=chunk.length;if(received>upload)req.destroy()});
    req.on('end',()=>{
      if(received!==upload)return finish(400);
      res.setHeader('X-Received-Bytes',received);
      finish(204);
    });
  });
  server.maxConnections=10;
  server.maxRequestsPerSocket=1;
  server.setTimeout(5000,s=>s.destroy());
  return server;
}
