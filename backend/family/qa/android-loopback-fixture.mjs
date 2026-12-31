// Disposable CI emulator fixture, not a deployable service.
// Synthetic actors and their test-only labels exist only in this process.
import { createServer } from 'node:http';
import { randomUUID } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { PGlite } from '@electric-sql/pglite';
import { createFamilyCommands, createFamilyHandler } from '../family-api.mjs';
import { createCommercialAuthStore, createCommercialAuthHandler } from '../commercial-auth.mjs';
import { createCommercialFamilyHandler } from '../commercial-web.mjs';

const db = new PGlite();
await db.exec(`
    create role anon nologin;
    create role authenticated nologin;
    create role service_role nologin bypassrls;
    create role family_backend nologin nobypassrls;
    create schema auth;
    create function auth.uid() returns uuid language sql stable as
      $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
    grant usage on schema auth to anon,authenticated,service_role,family_backend;
    grant execute on function auth.uid() to anon,authenticated,service_role,family_backend;
`);
await db.exec(await readFile(new URL('../schema.prototype.sql',import.meta.url),'utf8'));
for (const schema of ['../schema.commercial-auth.sql','../schema.bonus.sql','../schema.session-renewal.sql','../schema.account-deletion.sql'])
    await db.exec(await readFile(new URL(schema,import.meta.url),'utf8'));
let queue = Promise.resolve();
const query = (sql,params=[]) => {
    const result = queue.then(async()=>{
        await db.exec('set role family_backend');
        try { return await db.query(sql,params); }
        finally { await db.exec('reset role'); }
    });
    queue = result.catch(()=>{});
    return result;
};
const actors = new Map([
    ['fixture-parent-not-a-credential',{uid:randomUUID(),kind:'parent'}],
    ['fixture-device-not-a-credential',{uid:randomUUID(),kind:'device'}],
    ['fixture-other-parent-not-a-credential',{uid:randomUUID(),kind:'parent'}],
]);
const store=createCommercialAuthStore(query);
const family=createFamilyHandler({
    authenticate:async token=>actors.get(token)??await store.authenticate(token),
    commands:createFamilyCommands(query)
});
// Synthetic assertion only, never accepts a real Google token; each challenge
// produces a separate disposable parent. Challenge consumption still uses SQL.
const commercialFamily=createCommercialFamilyHandler(query,store);
const auth=createCommercialAuthHandler({
    store,allowAttempt:async()=>true,
    verifyGoogle:async assertion=>{
        const nonce=/^fixture-assertion-([A-Za-z0-9_-]{43})$/.exec(assertion)?.[1];
        if(nonce)return {sub:'loopback-'+nonce,nonce};
        const deletion=/^fixture-delete-([A-Za-z0-9_-]{43})\.([A-Za-z0-9_-]{43})$/.exec(assertion);
        return deletion?{sub:'loopback-'+deletion[1],nonce:deletion[2]}:null;
    }
});
const handler=request=>new URL(request.url).pathname.startsWith('/v1/auth/')?auth(request):
    actors.has((request.headers.get('Authorization')??'').slice(7))?family(request):commercialFamily(request);
const server=createServer({requestTimeout:10_000,headersTimeout:5_000},async(req,res)=>{
    try {
        if(req.url==='/health'){res.writeHead(200,{'Content-Length':'2'});res.end('OK');return;}
        const chunks=[];let length=0;
        for await(const chunk of req){length+=chunk.length;if(length>8192)throw Error('too big');chunks.push(chunk);}
        const request=new Request(new URL(req.url,'http://localhost'),{
            method:req.method,headers:req.headers,
            ...(req.method==='POST'?{body:Buffer.concat(chunks)}:{})
        });
        const response=await handler(request);
        // Deliberately sever the TEST socket only after a successful DB commit.
        if(((req.url==='/v1/auth/renew-safe' && req.headers['x-qa-drop-renewal-response']==='1') || (req.url==='/v1/auth/account-delete' && req.headers['x-qa-drop-deletion-response']==='1')) && response.status===200){
            await response.arrayBuffer();
            res.destroy();
            return;
        }
        const data=Buffer.from(await response.arrayBuffer());
        res.writeHead(response.status,{'Content-Type':'application/json','Content-Length':data.length,'Connection':'close'});
        res.end(data);
    } catch { res.writeHead(500,{'Content-Length':'2'});res.end('{}'); }
});
server.listen(8766,'127.0.0.1',()=>console.log('Disposable Android test fixture ready'));
process.on('SIGTERM',()=>server.close(()=>void db.close()));
