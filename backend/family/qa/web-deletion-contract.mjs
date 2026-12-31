// QA-only isolated web account erasure transport. Not routed or packaged.
// The caller supplies a cryptographic Google verifier and distributed limiter.
import {createHash,randomBytes} from 'node:crypto';
const hash=value=>createHash('sha256').update(value,'ascii').digest();
const opaque=()=>randomBytes(32).toString('base64url');
const canonical=value=>typeof value==='string'&&/^[A-Za-z0-9_-]{43}$/.test(value)&&
  Buffer.from(value,'base64url').length===32&&Buffer.from(value,'base64url').toString('base64url')===value;
const response=(status,data)=>new Response(JSON.stringify(data),{status,headers:{
  'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store','X-Content-Type-Options':'nosniff',
  'Referrer-Policy':'no-referrer'
}});
async function body(request,keys){
  if(request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase()!=='application/json'||!request.body)return null;
  const len=request.headers.get('Content-Length');
  if(len!==null&&(!/^\d+$/.test(len)||Number(len)>8192))return null;
  const reader=request.body.getReader();const chunks=[];let size=0;
  try{
    for(;;){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;
      if(size>8192){await reader.cancel();return null;}chunks.push(value);}
    const json=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(Buffer.concat(chunks)));
    if(!json||typeof json!=='object'||Array.isArray(json)||Object.keys(json).length!==keys.length||
       keys.some(k=>!Object.hasOwn(json,k)))return null;return json;
  }catch{return null;}finally{reader.releaseLock();}
}

export function createWebDeletionContract({query,verifyGoogle,allowAttempt,origin}){
  if(typeof query!=='function'||typeof verifyGoogle!=='function'||typeof allowAttempt!=='function')
    throw new TypeError('Explicit scoped adapters required');
  const url=new URL(origin);if(url.protocol!=='https:'||url.origin!==origin)throw new TypeError('Exact HTTPS origin required');
  const scalar=async(sql,args)=>(await query(sql,args)).rows[0]?.result;
  return async request=>{
    if(request.headers.get('Origin')!==origin||new URL(request.url).origin!==origin)return response(403,{error:'origin_not_allowed'});
    if(request.method!=='POST')return response(405,{error:'method_not_allowed'});
    const path=new URL(request.url).pathname;
    if(!['/web/account-delete/challenge','/web/account-delete/confirm','/web/account-delete/status'].includes(path))
      return response(404,{error:'not_found'});
    try{
      if(await allowAttempt(request,path)!==true)return response(429,{error:'rate_limited'});
      if(path.endsWith('/challenge')){
        if(!await body(request,[]))return response(400,{error:'invalid_input'});
        const nonce=opaque(),proof=opaque();
        if(await scalar('select family_private.qa_issue_web_erase($1,$2) as result',[hash(nonce),hash(proof)])!==true)
          return response(503,{error:'unavailable'});
        return response(200,{nonce,proof,expiresInSeconds:300});
      }
      if(path.endsWith('/status')){
        const b=await body(request,['nonce','proof']);
        if(!b||!canonical(b.nonce)||!canonical(b.proof))return response(400,{error:'invalid_input'});
        const state=await scalar('select family_private.qa_web_erase_status($1,$2) as result',[hash(b.nonce),hash(b.proof)]);
        if(!['deleted','unknown'].includes(state))return response(503,{error:'unavailable'});
        return response(200,{state});
      }
      const b=await body(request,['idToken','proof','confirm']);
      if(!b||!canonical(b.proof)||typeof b.idToken!=='string'||!b.idToken.length||b.idToken.length>8192||b.confirm!==true)
        return response(400,{error:'invalid_input'});
      const verified=await verifyGoogle(b.idToken);
      if(!verified||typeof verified.sub!=='string'||verified.sub.length<1||verified.sub.length>255||!canonical(verified.nonce))
        return response(401,{error:'google_authentication_failed'});
      const state=await scalar('select family_private.qa_web_erase($1,$2,$3,$4) as result',
        [verified.sub,hash(verified.nonce),hash(b.proof),hash(b.idToken)]);
      if(state==='unauthorized')return response(401,{error:'deletion_not_authorized'});
      if(!['deleted','absent'].includes(state))return response(503,{error:'unavailable'});
      return response(200,{state});
    }catch{return response(503,{error:'unavailable'});}
  };
}
