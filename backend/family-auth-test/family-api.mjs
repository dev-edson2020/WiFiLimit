import { createHash, randomBytes, randomInt, createHmac } from 'node:crypto';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const isUuid = value => typeof value === 'string' && UUID.test(value);
const int = (value, min, max) => Number.isInteger(value) && value >= min && value <= max;
const decimal = (value, minimum = 0n) => typeof value === 'string' && /^(0|[1-9][0-9]{0,18})$/.test(value) &&
  BigInt(value) >= minimum && BigInt(value) <= 9223372036854775807n;
const bool = value => typeof value === 'boolean';
const childName = value => typeof value === 'string' && value === value.trim() && value.length >= 1 && value.length <= 48 && !/[\u0000-\u001f\u007f-\u009f]/u.test(value);
const hash = token => createHash('sha256').update(token, 'ascii').digest();
const statusValues = new Set(['inactive','counting','blocked','paused','error']);
const validDay=d=>typeof d==='string' && /^20\d\d-\d\d-\d\d$/.test(d) &&
  Number.isFinite(Date.parse(d)) && new Date(d).toISOString().slice(0,10)===d;
const MAX_BODY = 8192;
const NOTICE_VERSION = 'family-alpha-v1';
class HttpProblem extends Error {
  constructor(status, code) { super(code); this.status = status; this.code = code; }
}
function reply(status, body) {
  return new Response(JSON.stringify(body), { status, headers: {
    'Content-Type':'application/json; charset=utf-8', 'Cache-Control':'no-store',
    'X-Content-Type-Options':'nosniff',
  } });
}
async function jsonBody(request, expectedKeys) {
  if (request.headers.get('Content-Type')?.split(';')[0].trim().toLowerCase() !== 'application/json') {
    throw new HttpProblem(415, 'json_required');
  }
  const length = request.headers.get('Content-Length');
  if (length !== null && (!/^\d+$/.test(length) || Number(length) > MAX_BODY)) throw new HttpProblem(413,'body_limit');
  if (!request.body) throw new HttpProblem(400,'invalid_body');
  const reader = request.body.getReader();
  const chunks=[]; let total=0;
  try {
    for (;;) {
      const {done,value} = await reader.read();
      if(done) break;
      total += value.byteLength;
      if(total > MAX_BODY) { await reader.cancel(); throw new HttpProblem(413,'body_limit'); }
      chunks.push(value);
    }
  } finally { reader.releaseLock(); }
  try {
    const bytes = Buffer.concat(chunks);
    const parsed = JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes));
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed) ||
        Object.keys(parsed).some(key => !expectedKeys.includes(key)) ||
        expectedKeys.some(key => !Object.hasOwn(parsed,key))) throw new Error('shape');
    return parsed;
  } catch { throw new HttpProblem(400,'invalid_body'); }
}
function authorize(actor, kind) { if (actor.kind !== kind) throw new HttpProblem(403,'not_authorized'); }
function requireInput(value) { if (!value) throw new HttpProblem(400,'invalid_input'); }

/**
 * Portable, local-testable HTTP contract. Production adapters must provide
 * authentic verified sessions and a privileged, server-only DB connection.
 * No default authentication, no local fake login, no service key in code.
 */
export function createFamilyHandler({ authenticate, commands, labCodeKey }) {
  if(labCodeKey && (!Buffer.isBuffer(labCodeKey)||labCodeKey.length!==32)) throw Error('invalid lab key');
  const tag=code=>createHmac('sha256',labCodeKey).update(code).digest();
  if (typeof authenticate !== 'function' || !commands) throw new TypeError('Explicit adapters required');
  return async function handle(request) {
    try {
      const authorization = request.headers.get('Authorization') ?? '';
      if (!authorization.startsWith('Bearer ') || authorization.length < 8 || authorization.length > 8192) {
        return reply(401,{error:'authentication_required'});
      }
      const actor=await authenticate(authorization.slice(7));
      if (!actor || !isUuid(actor.uid) || !['parent','device'].includes(actor.kind)) {
        return reply(401,{error:'authentication_required'});
      }
      const path = new URL(request.url).pathname;
      if (request.method === 'GET' && path === '/v1/links') {
        return reply(200,{links:await commands.listLinks(actor.uid)});
      }
      if (request.method === 'GET' && path === '/v1/children') {
        authorize(actor,'parent');
        return reply(200,{children:await commands.listChildren(actor.uid)});
      }
      if (request.method !== 'POST') return reply(405,{error:'method_not_allowed'});
      switch(path) {
        case '/v1/register': {
          const b=await jsonBody(request,['consent','noticeVersion']);
          requireInput(b.consent===true&&b.noticeVersion===NOTICE_VERSION);
          const registered=await commands.register(actor.uid,actor.kind,NOTICE_VERSION,true);
          return registered?reply(200,{registered:true,role:actor.kind}):reply(409,{error:'registration_not_completed'});
        }
        case '/v1/children/create': {
          authorize(actor,'parent');
          const b=await jsonBody(request,['displayName']);
          requireInput(childName(b.displayName));
          const childId=await commands.createChild(actor.uid,b.displayName);
          return childId?reply(201,{childId,displayName:b.displayName}):reply(409,{error:'child_not_created'});
        }
        case '/v1/children/rename': {
          authorize(actor,'parent');
          const b=await jsonBody(request,['childId','displayName']);
          requireInput(isUuid(b.childId)&&childName(b.displayName));
          return await commands.renameChild(actor.uid,b.childId,b.displayName)?reply(200,{updated:true}):reply(404,{error:'not_found'});
        }
        case '/v1/children/assign': {
          authorize(actor,'parent');
          const b=await jsonBody(request,['childId','linkId']);
          requireInput(isUuid(b.childId)&&isUuid(b.linkId));
          return await commands.assignChild(actor.uid,b.childId,b.linkId)?reply(200,{assigned:true}):reply(404,{error:'not_found'});
        }
        case '/v1/pairing/invite': {
          authorize(actor,'parent');
          await jsonBody(request,[]);
          const token=randomBytes(24).toString('base64url');
          const id=await commands.issueInvite(actor.uid,hash(token));
          if (!id) return reply(409,{error:'invite_not_created'});
          let code;
          if(labCodeKey){
            const candidate=String(randomInt(1000000)).padStart(6,'0');
            if(await commands.attachCode(id,actor.uid,tag(candidate))) code=candidate;
          }
          return reply(201,{inviteId:id,token,expiresInSeconds:300,code});
        }
        case '/v1/pairing/claim-code': {
          authorize(actor,'device');
          if(!labCodeKey) return reply(404,{error:'unavailable'});
          const b=await jsonBody(request,['code','consent']);
          requireInput(typeof b.code==='string'&&/^[0-9]{6}$/.test(b.code)&&b.consent===true);
          const outcome=await commands.claimCode(actor.uid,tag(b.code));
          if(outcome==='rate_limit')return reply(429,{error:'rate_limit'});
          if(outcome==='claimed')return reply(200,{state:'claimed',pendingParentApproval:true});
          if(outcome==='not_claimed')return reply(409,{error:'invite_not_claimed'});
          return reply(503,{error:'pairing_unavailable'});
        }
        case '/v1/pairing/claim': {
          authorize(actor,'device');
          const b=await jsonBody(request,['inviteId','token','consent']);
          requireInput(isUuid(b.inviteId)&&typeof b.token==='string'&&/^[A-Za-z0-9_-]{32}$/.test(b.token)&&b.consent===true);
          const ok=await commands.claimInvite(b.inviteId,actor.uid,hash(b.token),true);
          return ok?reply(200,{state:'claimed',pendingParentApproval:true}):reply(409,{error:'invite_not_claimed'});
        }
        case '/v1/pairing/approve': {
          authorize(actor,'parent');
          const b=await jsonBody(request,['inviteId']);
          requireInput(isUuid(b.inviteId));
          const id=await commands.approveInvite(b.inviteId,actor.uid);
          return id?reply(200,{linkId:id,state:'approved'}):reply(409,{error:'invite_not_approved'});
        }
        case '/v1/pairing/revoke': {
          const b=await jsonBody(request,['inviteId']);
          requireInput(isUuid(b.inviteId));
          return await commands.revokeInvite(b.inviteId,actor.uid)?reply(200,{revoked:true}):reply(404,{error:'not_found'});
        }
        case '/v1/links/revoke': {
          const b=await jsonBody(request,['linkId']);
          requireInput(isUuid(b.linkId));
          return await commands.revokeLink(b.linkId,actor.uid)?reply(200,{revoked:true}):reply(404,{error:'not_found'});
        }
        case '/v1/policy': {
          authorize(actor,'parent');
          const b=await jsonBody(request,['linkId','expectedRevision','limitMinutes','scheduleEnabled','dayMask','startMinute','endMinute','manualPause']);
          requireInput(isUuid(b.linkId)&&decimal(b.expectedRevision)&&int(b.limitMinutes,1,1440)&&bool(b.scheduleEnabled)&&
            int(b.dayMask,0,127)&&int(b.startMinute,0,1439)&&int(b.endMinute,0,1439)&&bool(b.manualPause)&&
            (!b.scheduleEnabled||(b.dayMask>0&&b.startMinute!==b.endMinute)));
          const revision=await commands.publishPolicy(actor.uid,b);
          return revision===null?reply(409,{error:'policy_not_updated'}):reply(200,{revision:String(revision),status:'pending_device_confirmation'});
        }
        case '/v1/bonus': {
          authorize(actor,'parent');
          const b=await jsonBody(request,['linkId','expectedRevision','requestId','day','minutes']);
          requireInput(isUuid(b.linkId)&&decimal(b.expectedRevision,1n)&&isUuid(b.requestId)&&validDay(b.day)&&[15,30,60].includes(b.minutes));
          const revision=await commands.grantToday(actor.uid,b);
          return revision===null?reply(409,{error:'bonus_conflict'}):reply(200,{revision:String(revision),status:'pending_device_confirmation'});
        }
        case '/v1/report-clock': {
          authorize(actor,'device');
          const b=await jsonBody(request,['linkId','appliedRevision','reportSeq','usedSeconds','status','zone','day','extraMinutes']);
          requireInput(isUuid(b.linkId)&&decimal(b.appliedRevision,1n)&&decimal(b.reportSeq,1n)&&int(b.usedSeconds,0,86400)&&
            statusValues.has(b.status)&&validDay(b.day)&&typeof b.zone==='string'&&/^[A-Za-z0-9_+\/-]{1,80}$/.test(b.zone)&&int(b.extraMinutes,0,1440));
          return await commands.clockReport(actor.uid,b)?reply(200,{accepted:true}):reply(409,{error:'clock_conflict'});
        }
        case '/v1/report': {
          authorize(actor,'device');
          const b=await jsonBody(request,['linkId','appliedRevision','reportSeq','usedSeconds','status']);
          requireInput(isUuid(b.linkId)&&decimal(b.appliedRevision)&&decimal(b.reportSeq,1n)&&int(b.usedSeconds,0,86400)&&statusValues.has(b.status));
          return await commands.reportStatus(actor.uid,b)?reply(200,{accepted:true}):reply(409,{error:'report_not_accepted'});
        }
        default: return reply(404,{error:'not_found'});
      }
    } catch(error) {
      if(error instanceof HttpProblem) return reply(error.status,{error:error.code});
      // Do not log raw authorization, invitation tokens, body or SQL parameters.
      return reply(500,{error:'server_error'});
    }
  };
}

/** Parameterized SQL adapter for a server-only DB session. */
export function createFamilyCommands(query) {
  if(typeof query!=='function') throw new TypeError('Database adapter required');
  const value=async(sql,params)=>(await query(sql,params)).rows[0]?.result??null;
  return {
    register:(uid,kind,notice,consent)=>value('select family_private.register_actor($1,$2,$3,$4) as result',[uid,kind,notice,consent]),
    createChild:(uid,name)=>value('select family_private.create_child($1,$2) as result',[uid,name]),
    renameChild:(uid,id,name)=>value('select family_private.rename_child($1,$2,$3) as result',[uid,id,name]),
    assignChild:(uid,id,link)=>value('select family_private.assign_child($1,$2,$3) as result',[uid,id,link]),
    listChildren:async uid => (await query(`
      select c.id as child_id,c.display_name,c.created_at,
        count(l.id)::integer as linked_devices
      from family_private.child_profiles c
      left join public.family_links l on l.child_id=c.id and l.parent_uid=c.parent_uid and l.active
      where c.parent_uid=$1
      group by c.id,c.display_name,c.created_at
      order by c.created_at,c.id
      limit 50
    `,[uid])).rows,
    attachCode:async(id,uid,tag)=>{
      try{return await value("update family_private.invites set short_tag=$3 where id=$1 and parent_uid=$2 and state='open' and short_tag is null returning true as result",[id,uid,tag])}
      catch(e){if(e.code==='23505')return false;throw e}
    },
    claimCode:(uid,tag)=>value('select family_private.claim_short($1,$2) as result',[uid,tag]),
    issueInvite:(uid,digest)=>value('select family_private.issue_invite($1,$2) as result',[uid,digest]),
    claimInvite:(id,uid,digest,consent)=>value('select family_private.claim_invite($1,$2,$3,$4) as result',[id,uid,digest,consent]),
    approveInvite:(id,uid)=>value('select family_private.approve_invite($1,$2) as result',[id,uid]),
    revokeInvite:(id,uid)=>value('select family_private.revoke_invite($1,$2) as result',[id,uid]),
    revokeLink:(id,uid)=>value('select family_private.revoke_link($1,$2) as result',[id,uid]),
    publishPolicy:(uid,b)=>value('select family_private.publish_policy($1,$2,$3,$4,$5,$6,$7,$8,$9) as result',
      [b.linkId,uid,b.expectedRevision,b.limitMinutes,b.scheduleEnabled,b.dayMask,b.startMinute,b.endMinute,b.manualPause]),
    grantToday:(uid,b)=>value('select family_private.grant_today($1,$2,$3,$4,$5,$6) as result',
      [b.linkId,uid,b.expectedRevision,b.requestId,b.day,b.minutes]),
    clockReport:(uid,b)=>value('select family_private.clock_report($1,$2,$3,$4,$5,$6,$7,$8,$9) as result',
      [b.linkId,uid,b.appliedRevision,b.reportSeq,b.usedSeconds,b.status,b.zone,b.day,b.extraMinutes]),
    reportStatus:(uid,b)=>value('select family_private.report_status($1,$2,$3,$4,$5,$6) as result',
      [b.linkId,uid,b.appliedRevision,b.reportSeq,b.usedSeconds,b.status]),
    listLinks:async uid => (await query(`
      select l.id as link_id,
        case when l.parent_uid=$1 then 'parent' else 'device' end as role,
        case when l.parent_uid=$1 then l.child_id else null end as child_id,
        l.created_at, p.revision::text as revision, p.limit_minutes,
        p.schedule_enabled,p.day_mask,p.start_minute,p.end_minute,p.manual_pause,
        coalesce(to_jsonb(p) ? 'bonus_minutes',false) as bonus_capable,
        to_jsonb(p)->'bonus_minutes' as bonus_minutes,to_jsonb(p)->>'bonus_date' as bonus_date,
        to_jsonb(p)->>'bonus_until' as bonus_until,to_jsonb(p)->>'grant_zone' as grant_zone,
        clock_timestamp() as server_time,
        case when to_jsonb(s)->>'clock_sequence'=s.report_seq::text and s.reported_at>clock_timestamp()-interval '90 seconds'
              and s.applied_revision=p.revision and s.status in ('counting','blocked','paused')
             then to_jsonb(s)->>'bonus_day' end as eligible_day,
        case when (to_jsonb(p)->>'bonus_until')::timestamptz>clock_timestamp() and to_jsonb(s)->>'clock_sequence' is distinct from s.report_seq::text then null else s.applied_revision::text end as applied_revision,s.used_seconds,s.status,s.reported_at
      from public.family_links l
      left join public.family_policies p on p.link_id=l.id
      left join public.family_device_status s on s.link_id=l.id
      where l.active and (l.parent_uid=$1 or l.device_uid=$1)
      order by l.created_at desc limit 50
    `,[uid])).rows,
  };
}

/** Optional future production verifier: validates bearer with Supabase Auth.
 * Does not trust body IDs or user_metadata. Parent registration still must
 * be done server-side, after consent; the SQL functions check registration.
 */
export function createSupabaseAuthenticator({ url, publishableKey, fetchImpl = fetch }) {
  const endpoint = new URL(url);
  if(endpoint.protocol!=='https:' || endpoint.username || endpoint.password || endpoint.search || endpoint.hash ||
     (endpoint.pathname!=='' && endpoint.pathname!=='/')) throw new TypeError('Expected HTTPS Supabase origin');
  if(typeof publishableKey!=='string'||!publishableKey.startsWith('sb_publishable_')) {
    throw new TypeError('A publishable API key is required');
  }
  const userUrl=new URL('/auth/v1/user',endpoint);
  return async token => {
    try {
      const response=await fetchImpl(userUrl,{headers:{apikey:publishableKey,Authorization:'Bearer '+token},
        redirect:'error',cache:'no-store',signal:AbortSignal.timeout(8000)});
      if(!response.ok) return null;
      const user=await response.json();
      if(!isUuid(user.id)) return null;
      if(user.is_anonymous===true) return {uid:user.id,kind:'device'};
      if(user.is_anonymous===false && typeof user.email_confirmed_at==='string' && user.email_confirmed_at.length>0)
        return {uid:user.id,kind:'parent'};
      return null;
    } catch { return null; }
  };
}
