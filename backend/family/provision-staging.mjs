import pg from 'pg';
import { randomBytes } from 'node:crypto';
import { writeFile, unlink } from 'node:fs/promises';
import { resolve } from 'node:path';
import { bootstrapStagingDatabase,validateStagingDbUrl } from './staging-db.mjs';
import { createStagingIdentities } from './staging-auth.mjs';

async function main() {
  if(process.env.FAMILY_STAGING_PROVISION_CONFIRM!=='CREATE_DEDICATED_EMPTY_STAGING')
    throw new Error('Explicit consent to initialize an empty staging DB required');
  const admin=validateStagingDbUrl(process.env.FAMILY_STAGING_ADMIN_URL);
  const password=randomBytes(32).toString('base64url');
  const runtime=new URL(admin.toString());runtime.username='family_api';runtime.password=password;
  const identities=createStagingIdentities();
  const envFile=resolve('.env.staging.runtime');
  const clientFile=resolve('.env.staging.clients');
  const files=[];
  let db,attempted=false;
  try{
    // Each file is created privately and exclusively; never overwrite a key.
    await writeFile(envFile,[
      'FAMILY_STAGING_ENABLED=true','FAMILY_BEHIND_TLS_PROXY=true',
      'FAMILY_STAGING_DATABASE_URL='+runtime.toString(),
      "FAMILY_STAGING_ACTORS_JSON='"+JSON.stringify(identities.actors)+"'",
      'FAMILY_STAGING_END_AT='+identities.endsAt,
    ].join('\n')+'\n',{flag:'wx',mode:0o600});files.push(envFile);
    await writeFile(clientFile,JSON.stringify({expiresAt:identities.endsAt,clients:identities.clients},null,2),{flag:'wx',mode:0o600});files.push(clientFile);
    db=new pg.Client({connectionString:admin.toString(),ssl:{rejectUnauthorized:true},enableChannelBinding:true,connectionTimeoutMillis:10000});
    await db.connect();
    attempted=true;
    await bootstrapStagingDatabase(db,password);
    console.log('Dedicated staging DB initialized. Private runtime and test identity files prepared.');
  }catch(error){
    // If COMMIT's response was lost, preserve the only runtime credential.
    if(!attempted)await Promise.all(files.map(f=>unlink(f).catch(()=>{})));
    else console.error('Initialization attempted; private files retained for reconciliation.');
    throw error;
  }finally{if(db)await db.end().catch(()=>{});}
}
main().catch(()=>{console.error('Provisioning failed; check empty dedicated DB, administrator access, TLS, or existing private files.');process.exitCode=1;});
