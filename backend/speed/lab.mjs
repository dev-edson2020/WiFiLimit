import {execFileSync} from 'node:child_process';
import {endpoint} from './endpoint.mjs';
import {pathToFileURL} from 'node:url';

export function ephemeral() {
  const pem=execFileSync('openssl',['req','-x509','-newkey','rsa:2048','-nodes','-days','1','-subj','/CN=localhost',
    '-addext','subjectAltName=IP:127.0.0.1','-keyout','-','-out','-'],{stdio:['ignore','pipe','ignore']}).toString();
  return {key:pem.match(/-----BEGIN PRIVATE KEY-----[^]*?-----END PRIVATE KEY-----/)[0],
    cert:pem.match(/-----BEGIN CERTIFICATE-----[^]*?-----END CERTIFICATE-----/)[0]};
}
if(process.argv[1] && import.meta.url===pathToFileURL(process.argv[1]).href){
  const tls=ephemeral(),server=endpoint(tls);
  server.listen(0,'127.0.0.1',()=>console.log(server.address().port+' '+Buffer.from(tls.cert).toString('base64')));
  setTimeout(()=>server.close(),25000).unref();
}
