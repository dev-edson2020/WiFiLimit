/** Commercial authentication foundation, isolated from the time-limited laboratory.
 * Google assertion verification is real; test fixtures inject a verifier solely in tests.
 * An edge rate limiter is REQUIRED before these public routes may be enabled.
 * Never log Google ID tokens, raw nonces, invite secrets or opaque sessions.
 */
import { OAuth2Client } from 'google-auth-library';
import { createHash,randomBytes,randomUUID } from 'node:crypto';

const OPAQUE=/^[A-Za-z0-9_-]{43}$/;
const INVITE=/^[A-Za-z0-9_-]{32}$/;
const UUID=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const MAX=8192;
const canonicalOpaque=value=>typeof value==='string'&&OPAQUE.test(value)&&Buffer.from(value,'base64url').length===32&&Buffer.from(value,'base64url').toString('base64url')===value;
const hash=value=>createHash('sha256').update(value,'ascii').digest();
const opaque=()=>randomBytes(32).toString('base64url');
const json=(status,body)=>new Response(JSON.stringify(body),{status,headers:{
  'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'
}});
function bearer(request) {
  const header=request.headers.get('Authorization')??'';
  const match=/^Bearer ([A-Za-z0-9_-]{43})$/.exec(header);
  return match?.[1]??null;
}
async function body(request,keys) {
  if(request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase()!=='application/json')return null;
  const length=request.headers.get('Content-Length');
  if(length!==null&&(!/^\d+$/.test(length)||Number(length)>MAX))return null;
  if(!request.body)return null;
  const reader=request.body.getReader();
  const chunks=[];let size=0;
  try{
    for(;;){
      const {done,value}=await reader.read();if(done)break;
      size+=value.byteLength;
      if(size>MAX){await reader.cancel();return null;}
      chunks.push(value);
    }
    const v=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(Buffer.concat(chunks)));
    if(!v||typeof v!=='object'||Array.isArray(v)||Object.keys(v).length!==keys.length||
       keys.some(k=>!Object.hasOwn(v,k)))return null;
    return v;
  }catch{return null;}finally{reader.releaseLock();}
}

export function createGoogleIdVerifier(webClientId,{allowedTesterEmail=null}={}) {
  if(allowedTesterEmail!==null&&!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(allowedTesterEmail))
    throw new TypeError('Expected one closed-test Google account');
  if(typeof webClientId!=='string'||!/^[A-Za-z0-9_-]+\.apps\.googleusercontent\.com$/.test(webClientId))
    throw new TypeError('Configure the exact Google Web OAuth client ID');
  const client=new OAuth2Client(webClientId);
  return async idToken=>{
    try {
      const ticket=await client.verifyIdToken({idToken,audience:webClientId});
      const claims=ticket.getPayload();
      // Only Google's immutable subject identifies the account, never email.
      return validateVerifiedGoogleClaims(claims,webClientId,allowedTesterEmail);
    }catch{return null;}
  };
}

/** Called only after successful cryptographic verification; never trust raw decoded JWTs. */
export function validateVerifiedGoogleClaims(claims,webClientId,allowedTesterEmail=null) {
  if(!claims||claims.aud!==webClientId||!['accounts.google.com','https://accounts.google.com'].includes(claims.iss)||
    typeof claims.sub!=='string'||!claims.sub.length||claims.sub.length>255||
    typeof claims.nonce!=='string'||!OPAQUE.test(claims.nonce))return null;
  if(allowedTesterEmail!==null&&(claims.email_verified!==true||typeof claims.email!=='string'||
    claims.email.toLowerCase()!==allowedTesterEmail.toLowerCase()))return null;
  return {sub:claims.sub,nonce:claims.nonce};
}

export function createCommercialAuthStore(query) {
  if(typeof query!=='function')throw new TypeError('Explicit scoped DB query required');
  const scalar=async(sql,params)=>(await query(sql,params)).rows[0]?.result??null;
  return {
    resolveDeletion:(token,nonce)=>scalar('select family_private.resolve_account_deletion($1,$2) as result',[hash(token),hash(nonce)]),
    pruneDeletionArtifacts:()=>query('select family_private.prune_deletion_artifacts()'),
    deletionChallenge:(token,nonce)=>scalar('select family_private.issue_deletion_challenge($1,$2) as result',[hash(token),hash(nonce)]),
    deleteParent:(token,sub,nonce,assertion)=>scalar('select family_private.delete_commercial_parent($1,$2,$3,$4) as result',[hash(token),sub,hash(nonce),hash(assertion)]),
    releaseOnly:token=>canonicalOpaque(token)?scalar('select family_private.release_only_valid($1) as result',[hash(token)]):false,
    challenge:digest=>scalar('select family_private.issue_google_challenge($1) as result',[digest]),
    google:(sub,uid,nonce,session)=>scalar('select family_private.finish_google_login($1,$2,$3,$4) as result',[sub,uid,nonce,session]),
    enroll:(id,invite,uid,session)=>scalar('select family_private.enroll_commercial_device($1,$2,$3,$4) as result',[id,invite,uid,session]),
    authenticate:async token=>{
      if(typeof token!=='string'||!OPAQUE.test(token))return null;
      return (await query('select uid,kind from family_private.commercial_sessions where digest=$1 and revoked_at is null and expires_at>clock_timestamp()',[hash(token)])).rows[0]??null;
    },
    rotate:async(oldToken,newToken)=>(await query('select uid,kind from family_private.rotate_commercial_session($1,$2)',[hash(oldToken),hash(newToken)])).rows[0]??null,
    renewSafely:async(oldToken,candidate)=>(await query('select role,session_expires from family_private.renew_session_safe($1,$2)',[hash(oldToken),hash(candidate)])).rows[0]??null,
    sessionStatus:async token=>(await query('select kind as role,expires_at as session_expires from family_private.commercial_sessions where digest=$1 and revoked_at is null and expires_at>clock_timestamp()',[hash(token)])).rows[0]??null,
    revoke:async token=>Boolean((await query('update family_private.commercial_sessions set revoked_at=clock_timestamp() where digest=$1 and revoked_at is null returning uid',[hash(token)])).rowCount)
  };
}

export function createCommercialAuthHandler({verifyGoogle,store,allowAttempt}) {
  if(typeof verifyGoogle!=='function'||!store||typeof allowAttempt!=='function')
    throw new TypeError('Explicit verifier, session store, and abuse limiter required');
  return async request=>{
    if(request.headers.has('Origin'))return json(403,{error:'origin_not_allowed'});
    if(request.method!=='POST')return json(405,{error:'method_not_allowed'});
    const route=new URL(request.url).pathname;
    if(!['/v1/auth/google/challenge','/v1/auth/google','/v1/auth/device/claim','/v1/auth/renew','/v1/auth/renew-safe','/v1/auth/session-status','/v1/auth/logout','/v1/auth/account-delete/challenge','/v1/auth/account-delete','/v1/auth/account-delete/status'].includes(route))
      return json(404,{error:'not_found'});
    try{
      // Rate limiter supplied by a trusted deployment adapter, not client input.
      if(await allowAttempt(request,route)!==true)return json(429,{error:'rate_limited'});
      if(route==='/v1/auth/google/challenge'){
        if(!await body(request,[]))return json(400,{error:'invalid_input'});
        const nonce=opaque();
        if(!await store.challenge(hash(nonce)))return json(503,{error:'challenge_unavailable'});
        return json(200,{nonce,expiresInSeconds:300});
      }
      if(route==='/v1/auth/google'){
        const b=await body(request,['idToken','consent']);
        if(!b||typeof b.idToken!=='string'||b.idToken.length>MAX||b.consent!==true)return json(400,{error:'invalid_input'});
        const verified=await verifyGoogle(b.idToken);
        if(!verified||typeof verified.sub!=='string'||verified.sub.length<1||verified.sub.length>255||
          typeof verified.nonce!=='string'||!OPAQUE.test(verified.nonce))return json(401,{error:'google_authentication_failed'});
        const session=opaque();
        const uid=await store.google(verified.sub,randomUUID(),hash(verified.nonce),hash(session));
        if(!uid)return json(401,{error:'challenge_invalid_or_expired'});
        return json(200,{role:'parent',sessionToken:session,expiresInSeconds:2592000});
      }
      if(route==='/v1/auth/device/claim'){
        const b=await body(request,['inviteId','token','consent']);
        if(!b||typeof b.inviteId!=='string'||!UUID.test(b.inviteId)||typeof b.token!=='string'||
           !INVITE.test(b.token)||b.consent!==true)return json(400,{error:'invalid_input'});
        const session=opaque();
        const uid=await store.enroll(b.inviteId,hash(b.token),randomUUID(),hash(session));
        if(!uid)return json(409,{error:'invite_not_claimed'});
        return json(201,{role:'device',sessionToken:session,expiresInSeconds:2592000,pendingParentApproval:true});
      }
      const token=bearer(request);
      if(!token)return json(401,{error:'authentication_required'});
      if(route==='/v1/auth/account-delete/status'){
        if(!canonicalOpaque(token))return json(401,{error:'authentication_required'});
        const b=await body(request,['nonce']);
        if(!b||!canonicalOpaque(b.nonce))return json(400,{error:'invalid_input'});
        const state=await store.resolveDeletion(token,b.nonce);
        if(!['deleted','active','unknown'].includes(state))return json(503,{error:'authentication_unavailable'});
        return json(200,{state});
      }
      if(route==='/v1/auth/account-delete/challenge'||route==='/v1/auth/account-delete'){
        if(!canonicalOpaque(token))return json(401,{error:'authentication_required'});
        if(route.endsWith('/challenge')){
          if(!await body(request,[]))return json(400,{error:'invalid_input'});
          const nonce=opaque();
          if(await store.deletionChallenge(token,nonce)!==true)return json(401,{error:'authentication_required'});
          return json(200,{nonce,expiresInSeconds:300});
        }
        const b=await body(request,['idToken','confirm']);
        if(!b||typeof b.idToken!=='string'||!b.idToken.length||b.idToken.length>MAX||b.confirm!==true)
          return json(400,{error:'invalid_input'});
        const verified=await verifyGoogle(b.idToken);
        if(!verified||typeof verified.sub!=='string'||verified.sub.length<1||verified.sub.length>255||!canonicalOpaque(verified.nonce))
          return json(401,{error:'google_authentication_failed'});
        if(await store.deleteParent(token,verified.sub,verified.nonce,b.idToken)!==true)
          return json(401,{error:'deletion_not_authorized'});
        return json(200,{deleted:true});
      }
      if(route==='/v1/auth/renew-safe'||route==='/v1/auth/session-status'){
        if(!canonicalOpaque(token))return json(401,{error:'authentication_required'});
        const renewing=route==='/v1/auth/renew-safe';
        const b=await body(request,renewing?['candidate']:[]);
        if(!b||(renewing&&(!canonicalOpaque(b.candidate)||b.candidate===token)))return json(400,{error:'invalid_input'});
        let proof;
        try{proof=renewing?await store.renewSafely(token,b.candidate):await store.sessionStatus(token);}
        catch(error){if(error?.code==='23505')return json(401,{error:'authentication_required'});throw error;}
        if(!proof)return json(401,{error:'authentication_required'});
        if(!['parent','device'].includes(proof.role)||!Number.isFinite(new Date(proof.session_expires).getTime()))
          return json(503,{error:'authentication_unavailable'});
        return json(200,{role:proof.role,expiresAt:new Date(proof.session_expires).toISOString()});
      }
      if(!await body(request,[]))return json(400,{error:'invalid_input'});
      if(route==='/v1/auth/logout'){
        await store.revoke(token);
        return json(200,{revoked:true});
      }
      const next=opaque();
      const actor=await store.rotate(token,next);
      if(!actor)return json(401,{error:'authentication_required'});
      return json(200,{role:actor.kind,sessionToken:next,expiresInSeconds:2592000});
    }catch{return json(503,{error:'authentication_unavailable'});}
  };
}
