// Explicit QA adapter. Do not import in live runtime or provisioning.
import {createHash} from 'node:crypto';
const digest=value=>createHash('sha256').update(value,'ascii').digest();
const opaque=/^[A-Za-z0-9_-]{43}$/;
const json=(status,data)=>new Response(JSON.stringify(data),{status,headers:{'Content-Type':'application/json','Cache-Control':'no-store'}});

/** Isolate test of a contract: release-only credentials are never passed to
 * standard authentication, refresh, pairing, report, or account APIs.
 */
export function withReleaseOnly({query,handler}){
  return async request=>{
    const path=new URL(request.url).pathname;
    const bearer=request.headers.get('Authorization')??'';
    const token=bearer.startsWith('Bearer ')?bearer.slice(7):'';
    if(request.method==='GET' && path==='/v1/links' && opaque.test(token)){
      const rows=await query('select family_private.qa_release_only_valid($1) as allowed',[digest(token)]);
      if(rows.rows[0]?.allowed===true)return json(200,{links:[]});
    }
    return handler(request);
  };
}
