import { createServer } from 'node:http';
import { Readable } from 'node:stream';

/** All calls are fixed, parameterized statements from createFamilyCommands.
 * Role scoped to a single transaction; the pool never retains an elevated role.
 */
export function createScopedQuery(pool) {
  if(!pool || typeof pool.connect!=='function') throw new TypeError('Postgres pool required');
  return async (sql,params=[]) => {
    const client=await pool.connect();
    let discard;
    try {
      await client.query('BEGIN');
      await client.query('SET LOCAL ROLE family_backend');
      const result=await client.query(sql,params);
      await client.query('COMMIT');
      return result;
    } catch(error) {
      try { await client.query('ROLLBACK'); }
      catch { discard=new Error('Connection transaction cleanup failed'); }
      throw error;
    } finally { client.release(discard); }
  };
}

function required(env,key) {
  if(typeof env[key]!=='string' || !env[key].trim()) throw new Error('Missing required setting: '+key);
  return env[key].trim();
}

export function parseServerConfig(env) {
  let database;
  try { database=new URL(required(env,'FAMILY_DATABASE_URL')); }
  catch { throw new Error('Configure FAMILY_DATABASE_URL with dedicated database credentials'); }
  if(!['postgres:','postgresql:'].includes(database.protocol)||!database.hostname||
     !/^family_api(?:\.[a-z0-9-]+)?$/.test(decodeURIComponent(database.username))||
     !database.password||database.hash||[...database.searchParams.keys()].some(k=>/^ssl/i.test(k))) {
    throw new Error('Use a family_api dedicated DB login with SSL configured separately');
  }
  const ca=required(env,'FAMILY_DATABASE_CA_PEM').replace(/\\n/g,'\n');
  if(!ca.includes('-----BEGIN CERTIFICATE-----')) throw new Error('Expected database CA certificate PEM');
  const origin=env.FAMILY_WEB_ORIGIN?.trim()||null;
  if(origin) {
    let u;try{u=new URL(origin)}catch{throw new Error('Invalid FAMILY_WEB_ORIGIN')}
    if(u.origin!==origin||u.protocol!=='https:'||u.username||u.password) throw new Error('Use one exact HTTPS web origin');
  }
  const host=env.FAMILY_BIND_HOST||'127.0.0.1';
  if(!['127.0.0.1','0.0.0.0'].includes(host)||
     (host==='0.0.0.0'&&env.FAMILY_BEHIND_TLS_PROXY!=='true')) throw new Error('External bind requires an explicitly configured TLS reverse proxy');
  const port=Number(env.PORT||8080);
  if(!Number.isInteger(port)||port<1||port>65535)throw new Error('Invalid PORT');
  const authUrl=required(env,'FAMILY_SUPABASE_URL');
  const publicKey=required(env,'FAMILY_SUPABASE_PUBLISHABLE_KEY');
  if(!publicKey.startsWith('sb_publishable_'))throw new Error('Expected a Supabase publishable key');
  return {databaseUrl:database.toString(),ca,origin,host,port,authUrl,publicKey};
}

const jsonHeaders={'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
function writeJson(response,status,body,extra={}) {
  response.writeHead(status,{...jsonHeaders,...extra});
  response.end(JSON.stringify(body));
}

/** Network adapter for hosting behind TLS. HTTP requests only on explicitly allowed origin.
 * Native devices send bearer auth without an Origin; no cookie auth or ambient credentials.
 */
export function createFamilyHttpServer(handler,{allowedOrigin=null,healthCheck=null}={}) {
  if(typeof handler!=='function')throw new TypeError('Explicit API handler required');
  return createServer({requestTimeout:15_000,headersTimeout:10_000,maxHeaderSize:16_384},async(req,res)=>{
    const origin=req.headers.origin;
    const cors=origin&&origin===allowedOrigin?{'Access-Control-Allow-Origin':origin,'Vary':'Origin'}:{};
    if(origin&&!Object.keys(cors).length){ writeJson(res,403,{error:'origin_not_allowed'});return; }
    if(!req.url?.startsWith('/')||req.url.startsWith('//')){writeJson(res,400,{error:'invalid_path'},cors);return;}
    if(req.method==='OPTIONS'){
      if(!origin){writeJson(res,400,{error:'origin_required'});return;}
      const method=req.headers['access-control-request-method'];
      const requested=String(req.headers['access-control-request-headers']||'').split(',').map(x=>x.trim().toLowerCase()).filter(Boolean);
      if(!['GET','POST'].includes(method)||requested.some(x=>!['authorization','content-type'].includes(x))){
        writeJson(res,403,{error:'preflight_not_allowed'},cors);return;
      }
      res.writeHead(204,{...cors,'Access-Control-Allow-Methods':'GET, POST','Access-Control-Allow-Headers':'Authorization, Content-Type','Access-Control-Max-Age':'300'});
      res.end(); return;
    }
    if(!['GET','POST'].includes(req.method)){writeJson(res,405,{error:'method_not_allowed'},cors);return;}
    if(req.url==='/health'&&req.method==='GET'){
      let healthy=true;
      if(healthCheck)try{healthy=await healthCheck()===true}catch{healthy=false;}
      writeJson(res,healthy?200:503,{ok:healthy},cors);return;
    }
    try {
      const request=new Request(new URL(req.url,'http://localhost'),{method:req.method,headers:req.headers,
        ...(req.method==='POST'?{body:Readable.toWeb(req),duplex:'half'}:{})});
      const response=await handler(request);
      res.writeHead(response.status,{...Object.fromEntries(response.headers),...cors});
      res.end(Buffer.from(await response.arrayBuffer()));
    }catch{
      if(!res.headersSent)writeJson(res,500,{error:'server_error'},cors);else res.destroy();
    }
  });
}
