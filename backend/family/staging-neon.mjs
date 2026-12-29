import { createStagingWebHandler,makeVercelRuntime } from './staging-web.mjs';
import { validateStagingDbUrl } from './staging-db.mjs';

export const NEON_BRANCH_ID='br-quiet-band-blj5q9n0';
export const UNUSED_NEON_VARIABLES=['NEON_AI_GATEWAY_TOKEN','NEON_AI_GATEWAY_BASE_URL','NEON_AUTH_BASE_URL','NEON_AUTH_JWKS_URL','NEON_DATA_API_URL','AWS_ACCESS_KEY_ID','AWS_SECRET_ACCESS_KEY','AWS_ENDPOINT_URL_S3','AWS_REGION','PGHOST','PGHOST_UNPOOLED','PGUSER','PGPASSWORD','PGDATABASE','POSTGRES_HOST','POSTGRES_USER','POSTGRES_PASSWORD','POSTGRES_DATABASE','POSTGRES_URL','POSTGRES_URL_NO_SSL','POSTGRES_URL_NON_POOLING','POSTGRES_PRISMA_URL'];
export const DISABLED='disabled-for-staging';
const safeLog=reason=>console.error('Neon staging: '+reason);
export function makeNeonRuntime(env) {
  if(env.NEON_BRANCH_ID!==NEON_BRANCH_ID||env.NEON_BRANCH!=='main')throw new Error('Dedicated staging branch required');
  const unscoped=Object.keys(env).filter(k=>/^(POSTGRES_|PGHOST|PGUSER|PGPASSWORD|PGDATABASE|NEON_AI_GATEWAY_|NEON_AUTH_|NEON_DATA_API_|AWS_ACCESS_KEY_ID|AWS_SECRET_ACCESS_KEY)/.test(k)&&env[k]!==DISABLED);
  if(unscoped.length){safeLog('unexpected_credential_names '+unscoped.filter(k=>/^[A-Z0-9_]+$/.test(k)).join(','));throw new Error('Unrelated service credentials not permitted in staging');}
  // Neon injects its owner login by default. Override BOTH provider variables
  // with the same scoped login and refuse the request if either is an owner URL.
  const expected=validateStagingDbUrl(env.FAMILY_STAGING_DATABASE_URL,{runtime:true}).toString();
  for(const name of ['DATABASE_URL','DATABASE_URL_UNPOOLED']){
    if(validateStagingDbUrl(env[name],{runtime:true}).toString()!==expected)
      throw new Error('Unscoped provider credential');
  }
  const settings=Object.fromEntries(Object.entries(env).filter(([k])=>k.startsWith('FAMILY_')));
  return makeVercelRuntime(settings,{diagnostic:safeLog});
}
let runtime;
const handle=createStagingWebHandler({getRuntime:()=>runtime??=makeNeonRuntime(process.env),onError:error=>{const allowed=['Dedicated staging branch required','Unrelated service credentials not permitted in staging','Unscoped provider credential','Dedicated staging database required','Dedicated runtime DB login required','Invalid staging database URL','Unexpected database URL parameter','Explicit closed staging behind TLS required','Invalid staging identities','Staging expiry must be within seven days'];safeLog(allowed.includes(error?.message)?error.message:'runtime_not_ready');}});
export default {fetch:handle};
