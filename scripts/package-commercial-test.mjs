// Export an allowlisted, unconfigured CLOSED TEST service. No network, no deploy.
import {mkdir,readFile,writeFile,realpath,stat} from 'node:fs/promises';
import {resolve,dirname,join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {createHash} from 'node:crypto';

const root=resolve(dirname(fileURLToPath(import.meta.url)),'..','backend','family');
const files=['package.json','package-lock.json','commercial-test-runtime.mjs','commercial-test-db.mjs',
  'commercial-web.mjs','commercial-auth.mjs','family-api.mjs','transport.mjs','vercel.json'];
if(process.argv.length!==3)throw Error('Usage: node scripts/package-commercial-test.mjs NEW_DIRECTORY');
const dest=resolve(process.argv[2]);
// Require a new directory; do not overwrite staging, existing exports or user data.
await mkdir(dest,{recursive:false,mode:0o700});
const entries=[];
async function save(path,bytes){
  await writeFile(join(dest,path),bytes,{flag:'wx'});
  entries.push({path,sha256:createHash('sha256').update(bytes).digest('hex')});
}
for(const file of files){
  const source=join(root,file);
  if(await realpath(source)!==source||!(await stat(source)).isFile())throw Error('Unexpected source path');
  await save(file,await readFile(source));
}
const entry=await readFile(join(root,'commercial-test-entry.mjs'),'utf8');
if(!entry.includes("from './commercial-test-runtime.mjs'"))throw Error('Unexpected entry');
await mkdir(join(dest,'api'));
await save('api/index.mjs',entry.replace("from './commercial-test-runtime.mjs'","from '../commercial-test-runtime.mjs'"));
await writeFile(join(dest,'PACKAGE.json'),JSON.stringify({purpose:'closed-test-only',configured:false,files:entries},null,2)+'\n',{flag:'wx'});
console.log('Created unconfigured closed-test package: '+entries.length+' allowlisted files.');
