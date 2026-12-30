import pg from 'pg';
import {randomBytes} from 'node:crypto';
import {writeFile,unlink} from 'node:fs/promises';
import {bootstrapCommercialTestDatabase,validateCommercialTestDbUrl,LOGIN} from './commercial-test-db.mjs';
import {parseCommercialTestConfig} from './commercial-test-runtime.mjs';

async function main(){
  if(process.env.FAMILY_AUTH_TEST_PROVISION_CONFIRM!=='CREATE_DEDICATED_EMPTY_AUTH_TEST')throw new Error('Explicit empty test database provisioning required');
  const admin=validateCommercialTestDbUrl(process.env.FAMILY_AUTH_TEST_ADMIN_URL);
  const password=randomBytes(32).toString('base64url');
  const url=new URL(admin.toString());url.username=LOGIN;url.password=password;
  const runtime={FAMILY_AUTH_TEST_ENABLED:'true',FAMILY_AUTH_TEST_BEHIND_TLS:'true',FAMILY_AUTH_TEST_DATABASE_URL:url.toString(),
    FAMILY_AUTH_TEST_GOOGLE_WEB_CLIENT_ID:process.env.FAMILY_AUTH_TEST_GOOGLE_WEB_CLIENT_ID,
    FAMILY_AUTH_TEST_EMAIL:process.env.FAMILY_AUTH_TEST_EMAIL,
    FAMILY_AUTH_TEST_END_AT:new Date(Date.now()+7*86400000-1000).toISOString()};
  parseCommercialTestConfig(runtime);
  const file='.env.commercial-test.runtime';
  let client,created=false,attempted=false;
  try{
    await writeFile(file,JSON.stringify(runtime,null,2)+'\n',{flag:'wx',mode:0o600});created=true;
    client=new pg.Client({connectionString:admin.toString(),ssl:{rejectUnauthorized:true},enableChannelBinding:true,connectionTimeoutMillis:10000});
    await client.connect();attempted=true;
    await bootstrapCommercialTestDatabase(client,password);
    console.log('Dedicated test database initialized; scoped runtime config prepared privately.');
  }catch(error){if(created&&!attempted)await unlink(file).catch(()=>{});throw error;}finally{if(client)await client.end().catch(()=>{});}
}
main().catch(()=>{console.error('Provisioning failed; check dedicated empty database and TLS. Do not rerun blindly if initialization was attempted.');process.exitCode=1;});
