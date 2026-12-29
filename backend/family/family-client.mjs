/** Future browser client for the real family API. No simulated state, no
 * embedded API credentials, no storage of access tokens. Not wired to the
 * public Vercel preview until a dedicated backend is deployed. */
export class FamilyApiError extends Error {
  constructor(status,code) { super(code); this.name='FamilyApiError'; this.status=status; this.code=code; }
}
const allowedStates=new Set(['inactive','counting','blocked','paused','error']);

export class FamilyClient {
  #base;
  #token;
  #fetch;
  constructor({apiOrigin,getAccessToken,fetchImpl=fetch}) {
    const origin=new URL(apiOrigin);
    if(origin.protocol!=='https:'||origin.username||origin.password||origin.search||
       origin.hash||origin.pathname!=='/'||typeof getAccessToken!=='function')
      throw new TypeError('Explicit HTTPS origin and session adapter required');
    this.#base=origin.origin;
    this.#token=getAccessToken;
    this.#fetch=fetchImpl;
  }
  async #request(path,body) {
    const token=await this.#token();
    if(typeof token!=='string'||!token||token.length>8192)throw new FamilyApiError(401,'authentication_required');
    let res;
    try {
      res=await this.#fetch(this.#base+path,{
        method:body===undefined?'GET':'POST',
        headers:{Authorization:'Bearer '+token,...(body===undefined?{}:{'Content-Type':'application/json'})},
        ...(body===undefined?{}:{body:JSON.stringify(body)}),
        credentials:'omit',cache:'no-store',redirect:'error',signal:AbortSignal.timeout(8000),
      });
    } catch { throw new FamilyApiError(0,'connection_unavailable'); }
    const data=await res.json().catch(()=>null);
    if(!res.ok)throw new FamilyApiError(res.status,typeof data?.error==='string'?data.error:'server_error');
    if(!data||typeof data!=='object')throw new FamilyApiError(0,'invalid_response');
    return data;
  }
  register(noticeVersion,consent) { return this.#request('/v1/register',{noticeVersion,consent}); }
  createChild(displayName) { return this.#request('/v1/children/create',{displayName}); }
  renameChild(childId,displayName) { return this.#request('/v1/children/rename',{childId,displayName}); }
  assignChild(childId,linkId) { return this.#request('/v1/children/assign',{childId,linkId}); }
  async children() {
    const data=await this.#request('/v1/children');
    if(!Array.isArray(data.children))throw new FamilyApiError(0,'invalid_response');
    return data.children;
  }
  issueInvite() { return this.#request('/v1/pairing/invite',{}); }
  claimInvite(inviteId,token,consent) { return this.#request('/v1/pairing/claim',{inviteId,token,consent}); }
  approveInvite(inviteId) { return this.#request('/v1/pairing/approve',{inviteId}); }
  revokeInvite(inviteId) { return this.#request('/v1/pairing/revoke',{inviteId}); }
  revokeLink(linkId) { return this.#request('/v1/links/revoke',{linkId}); }
  async links() {
    const data=await this.#request('/v1/links');
    if(!Array.isArray(data.links))throw new FamilyApiError(0,'invalid_response');
    return data.links;
  }
  publishPolicy(policy) { return this.#request('/v1/policy',policy); }
  reportStatus(report) { return this.#request('/v1/report',report); }
}

/** A sent revision is not proof that a device applied it.
 * The panel should label stale reports as stale, not green/confirmed.
 */
export function confirmationState(link,nowMs=Date.now()) {
  if(link?.revision===null||typeof link?.revision!=='string')return {label:'not_configured',status:null};
  if(link.applied_revision!==link.revision)return {label:'waiting_confirmation',status:null};
  const reported=Date.parse(link.reported_at??'');
  const age=nowMs-reported;
  if(!Number.isFinite(age)||age<0||age>120_000||!allowedStates.has(link.status))
    return {label:'stale',status:null};
  return {label:'device_confirmed',status:link.status};
}

/** Summarize a family without conflating pending/offline reports with success.
 * A child may own several independently enforced links. This is not a shared budget. */
export function familyOverview(children, links, nowMs=Date.now()) {
  if(!Array.isArray(children)||!Array.isArray(links))throw new TypeError('Expected child and link arrays');
  const byId=new Map();
  for(const child of children){
    if(typeof child?.child_id!=='string'||typeof child?.display_name!=='string'||byId.has(child.child_id))
      throw new TypeError('Invalid child profile');
    byId.set(child.child_id,{childId:child.child_id,displayName:child.display_name,devices:[]});
  }
  const unassigned=[];
  for(const link of links){
    const device={linkId:link.link_id,limitMinutes:link.limit_minutes??null,
      usedSeconds:link.used_seconds??null,confirmation:confirmationState(link,nowMs)};
    const child=byId.get(link.child_id);
    if(child)child.devices.push(device);else unassigned.push(device);
  }
  const profiles=[...byId.values()].map(child=>({
    ...child,
    confirmedBlocked:child.devices.filter(d=>d.confirmation.label==='device_confirmed'&&d.confirmation.status==='blocked').length,
    confirmedDevices:child.devices.filter(d=>d.confirmation.label==='device_confirmed').length,
    pendingOrUnknown:child.devices.filter(d=>d.confirmation.label!=='device_confirmed').length
  }));
  return {profiles,unassigned};
}
