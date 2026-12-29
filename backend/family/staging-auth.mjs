import { createHash, randomBytes, randomUUID, timingSafeEqual } from 'node:crypto';

const TOKEN=/^[A-Za-z0-9_-]{43}$/;
const UUID=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const DIGEST=/^[0-9a-f]{64}$/;
const MAX_LIFETIME_MS=7*24*60*60*1000;
const sha = token => createHash('sha256').update(token,'ascii').digest();

/** Closed, short-lived test identities only; no public registration/passwords.
 * Raw tokens stay with the tester. Render receives digests, not the secrets. */
export function createStagingIdentities(now=Date.now()) {
  const endsAt=new Date(now+MAX_LIFETIME_MS).toISOString();
  const clients=['parent','parent','device','device','device','device'].map((kind,index)=>({
    label:kind==='parent'?'Responsável teste '+(index+1):'Aparelho teste '+(index-1),
    uid:randomUUID(),kind,token:randomBytes(32).toString('base64url'),endsAt,
  }));
  return {endsAt,clients,actors:clients.map(({uid,kind,token})=>({uid,kind,digest:sha(token).toString('hex')}))};
}

export function createStagingAuthenticator({actors,endsAt,clock=Date.now}) {
  const expiry=Date.parse(endsAt??'');
  const now=clock();
  if(!Number.isFinite(expiry)||expiry<=now||expiry-now>MAX_LIFETIME_MS+60_000)
    throw new Error('Staging expiry must be within seven days');
  if(!Array.isArray(actors)||actors.length<2||actors.length>6 ||
    !actors.some(a=>a?.kind==='parent')||!actors.some(a=>a?.kind==='device'))
    throw new Error('Invalid closed staging identities');
  const records=actors.map(a=>{
    if(!a||Object.keys(a).sort().join(',')!=='digest,kind,uid'||!UUID.test(a.uid)||!DIGEST.test(a.digest)||!['parent','device'].includes(a.kind))
      throw new Error('Invalid test identity');
    return {uid:a.uid,kind:a.kind,digest:Buffer.from(a.digest,'hex')};
  });
  if(new Set(actors.map(a=>a.uid)).size!==records.length||new Set(actors.map(a=>a.digest)).size!==records.length)
    throw new Error('Duplicate test identity');
  return async token=>{
    if(clock()>=expiry||typeof token!=='string'||!TOKEN.test(token))return null;
    const candidate=sha(token);
    let match=null;
    for(const row of records){
      if(timingSafeEqual(candidate,row.digest))match={uid:row.uid,kind:row.kind};
    }
    return match;
  };
}
