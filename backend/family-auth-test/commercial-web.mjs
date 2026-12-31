import { createFamilyCommands,createFamilyHandler } from './family-api.mjs';
import { createCommercialAuthHandler,createCommercialAuthStore,createGoogleIdVerifier } from './commercial-auth.mjs';

/** Commercial identities are registered atomically by Google login or QR.
 * A stale request authenticated just before deletion must not recreate them. */
export function createCommercialFamilyHandler(query,store=createCommercialAuthStore(query)){
    const commands=createFamilyCommands(query);
    commands.register=async(uid,kind)=>Boolean((await query(
        'select 1 from family_private.account_roles where uid=$1 and kind=$2',[uid,kind])).rowCount);
    const family=createFamilyHandler({authenticate:store.authenticate,commands});
    return async request=>{
        // Release-only credentials expose no other route or family identity.
        if(request.method==='GET'&&new URL(request.url).pathname==='/v1/links'){
            const match=/^Bearer ([A-Za-z0-9_-]{43})$/.exec(request.headers.get('Authorization')??'');
            try{
                if(match&&await store.releaseOnly(match[1])===true)
                    return new Response('{"links":[],"releaseOnly":true}',{status:200,headers:{'Content-Type':'application/json','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'}});
            }catch{return new Response('{"error":"authentication_unavailable"}',{status:503,headers:{'Content-Type':'application/json','Cache-Control':'no-store'}});}
        }
        return family(request);
    };
}

/** Deploy only behind HTTPS, in a separate commercial environment/database,
 * with an explicit distributed abuse limiter. Existing laboratory never imports this. */
export function createCommercialWebHandler({query,webClientId,allowAttempt,allowedTesterEmail=null}) {
    if(typeof allowAttempt!=='function')throw new TypeError('A trusted rate limiter is required');
    const store=createCommercialAuthStore(query);
    let lastPrune=0;
    const authentication=createCommercialAuthHandler({verifyGoogle:createGoogleIdVerifier(webClientId,{allowedTesterEmail}),store,
        allowAttempt:async(request,route)=>{
            if(await allowAttempt(request,route)!==true)return false;
            // Bounded maintenance on authorized rate-limited auth traffic.
            // Expiration is enforced independently of this cleanup.
            if(Date.now()-lastPrune>=300000){
                lastPrune=Date.now();
                await store.pruneDeletionArtifacts().catch(()=>{lastPrune=0;});
            }
            return true;
        }});
    const family=createCommercialFamilyHandler(query,store);
    return async request=>{
        if(request.headers.has('Origin'))
            return new Response('{"error":"origin_not_allowed"}',{status:403,headers:{'Content-Type':'application/json','Cache-Control':'no-store'}});
        return new URL(request.url).pathname.startsWith('/v1/auth/')?authentication(request):family(request);
    };
}
