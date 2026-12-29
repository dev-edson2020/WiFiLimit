// Prepared for a future explicitly authorized, one-time staging redeploy.
// It receives actor DIGESTS only, preserves previous database credentials,
// changes no database roles/resources, and never prints token/digest values.
import { promisify } from 'node:util';
import { execFile } from 'node:child_process';
import { createStagingAuthenticator } from './staging-auth.mjs';
import { NEON_BRANCH_ID } from './staging-neon.mjs';

const exec=promisify(execFile);
const project='weathered-breeze-94627983';
const slug='wifilimitstaging';
const expectedUrl='https://br-quiet-band-blj5q9n0-wifilimitstaging.compute.c-17.us-east-1.aws.neon.tech';
function check(value,reason){if(!value){const e=new Error(reason);e.safeReason=reason;throw e;}}
function expectedEndpoint(value){try{const u=new URL(value);return u.origin===expectedUrl&&u.pathname==='/'&&!u.username&&!u.password&&!u.search&&!u.hash;}catch{return false;}}
async function cli(args){
    const result=await exec(process.env.NEON_CLI_BIN,[...args,'--project-id',project],{
        env:{...process.env,NEON_API_KEY:process.env.NEON_STAGING_API_KEY,CI:'true',NO_COLOR:'1',DO_NOT_TRACK:'1'},
        timeout:180000,maxBuffer:512000
    });
    return result.stdout;
}
async function healthy(){
    const response=await fetch(expectedUrl+'/health',{redirect:'error',signal:AbortSignal.timeout(20000)});
    check(response.ok&&(await response.json()).ok===true,'health check failed');
    const unauth=await fetch(expectedUrl+'/v1/links',{redirect:'error',signal:AbortSignal.timeout(20000)});
    check(unauth.status===401,'anonymous request was not denied');
}
let phase='validation';
try{
    check(process.env.FAMILY_STAGING_ROTATE_CONFIRM==='ROTATE_TEST_IDENTITIES_ONLY','explicit confirmation required');
    check(process.env.NEON_STAGING_API_KEY&&process.env.NEON_CLI_BIN,'scoped key required');
    const {actors,endsAt}=JSON.parse(process.env.WIFILIMIT_LAB_VERIFIERS??'null');
    createStagingAuthenticator({actors,endsAt});
    check(Date.parse(endsAt)-Date.now()<=48*3600000+60000,'test identities must expire within 48 hours');
    phase='existing-deployment';
    const existing=JSON.parse(await cli(['functions','list','--branch',NEON_BRANCH_ID,'--output','json']));
    check(Array.isArray(existing)&&existing.length===1&&existing[0].slug===slug&&expectedEndpoint(existing[0].invocation_url),'unexpected function');
    await healthy();
    phase='rotate';
    // Neon docs: omitted env variables carry over unchanged. This replaces
    // exactly the two staging identity settings; no owner URL or DB changes.
    await cli(['functions','deploy',slug,'--src','staging-neon.mjs','--branch',NEON_BRANCH_ID,'--wait',
        '--env','FAMILY_STAGING_ACTORS_JSON='+JSON.stringify(actors),
        '--env','FAMILY_STAGING_END_AT='+endsAt]);
    phase='verify';
    const deployed=JSON.parse(await cli(['functions','get',slug,'--branch',NEON_BRANCH_ID,'--output','json']));
    check(expectedEndpoint(deployed.invocation_url)&&deployed.active_deployment?.status==='completed','wrong deployment');
    await healthy();
    console.log('Staging identity settings updated; health and anonymous denial verified.');
}catch(error){
    // No owner credentials, tokens, raw CLI output or actor digests in logs.
    console.error('Identity rotation stopped safely at phase '+phase+(error.safeReason?' · '+error.safeReason:Number.isInteger(error.code)?' · CLI exit '+error.code:''));
    process.exitCode=1;
}
