// Opt-in QA routes ONLY. No production server imports this module.
import {createHash} from 'node:crypto';
const hash=t=>createHash('sha256').update(t,'ascii').digest();
const valid=t=>typeof t==='string' && /^[A-Za-z0-9_-]{43}$/.test(t) &&
  Buffer.from(t,'base64url').length===32 && Buffer.from(t,'base64url').toString('base64url')===t;
const json=(status,data)=>new Response(JSON.stringify(data),{status,headers:{'Content-Type':'application/json','Cache-Control':'no-store'}});

export function qaRenewalHandler({query,allowAttempt,handler}){
  return async request=>{
    const path=new URL(request.url).pathname;
    if(!['/v1/auth/renew-safe','/v1/auth/session-status'].includes(path))return handler(request);
    if(request.method!=='POST')return json(405,{error:'method_not_allowed'});
    if(request.headers.has('Origin'))return json(403,{error:'origin_not_allowed'});
    try{if(await allowAttempt(request,path)!==true)return json(429,{error:'rate_limited'});}
    catch{return json(503,{error:'authentication_unavailable'});}
    const token=(request.headers.get('Authorization')??'').match(/^Bearer ([A-Za-z0-9_-]{43})$/)?.[1];
    if(!valid(token))return json(401,{error:'authentication_required'});
    if(request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase()!=='application/json')
      return json(400,{error:'invalid_input'});
    const reader=request.body?.getReader();
    if(!reader)return json(400,{error:'invalid_input'});
    let bytes=0, chunks=[];
    try{
      while(true){
        const {done,value}=await reader.read();
        if(done)break;
        bytes+=value.length;
        if(bytes>256){await reader.cancel();return json(400,{error:'invalid_input'});}
        chunks.push(value);
      }
    }catch{return json(400,{error:'invalid_input'});}finally{reader.releaseLock();}
    let body;
    try{body=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(Buffer.concat(chunks)));}
    catch{return json(400,{error:'invalid_input'});}
    if(!body||typeof body!=='object'||Array.isArray(body))return json(400,{error:'invalid_input'});
    try{
      let row;
      if(path.endsWith('/renew-safe')){
        if(Object.keys(body).length!==1||!valid(body.candidate)||body.candidate===token)
          return json(400,{error:'invalid_input'});
        row=(await query('select role,session_expires from family_private.qa_renew_session($1,$2)',[hash(token),hash(body.candidate)])).rows[0];
      }else{
        if(Object.keys(body).length!==0)return json(400,{error:'invalid_input'});
        row=(await query('select kind as role,expires_at as session_expires from family_private.commercial_sessions where digest=$1 and revoked_at is null and expires_at>clock_timestamp()',[hash(token)])).rows[0];
      }
      if(!row)return json(401,{error:'authentication_required'});
      return json(200,{role:row.role,expiresAt:new Date(row.session_expires).toISOString()});
    }catch{return json(503,{error:'authentication_unavailable'});}
  };
}
