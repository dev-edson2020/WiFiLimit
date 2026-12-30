import { createFamilyCommands,createFamilyHandler } from './family-api.mjs';
import { createCommercialAuthHandler,createCommercialAuthStore,createGoogleIdVerifier } from './commercial-auth.mjs';

/** Deploy only behind HTTPS, in a separate commercial environment/database,
 * with an explicit distributed abuse limiter. Existing laboratory never imports this. */
export function createCommercialWebHandler({query,webClientId,allowAttempt,allowedTesterEmail=null}) {
    if(typeof allowAttempt!=='function')throw new TypeError('A trusted rate limiter is required');
    const store=createCommercialAuthStore(query);
    const authentication=createCommercialAuthHandler({verifyGoogle:createGoogleIdVerifier(webClientId,{allowedTesterEmail}),store,allowAttempt});
    const family=createFamilyHandler({authenticate:store.authenticate,commands:createFamilyCommands(query)});
    return async request=>{
        if(request.headers.has('Origin'))
            return new Response('{"error":"origin_not_allowed"}',{status:403,headers:{'Content-Type':'application/json','Cache-Control':'no-store'}});
        return new URL(request.url).pathname.startsWith('/v1/auth/')?authentication(request):family(request);
    };
}
