import pg from 'pg';
import { createFamilyCommands, createFamilyHandler, createSupabaseAuthenticator } from './family-api.mjs';
import { createFamilyHttpServer,createScopedQuery,parseServerConfig } from './transport.mjs';

// Start only after a dedicated project, credentials, TLS and consent are
// provisioned. No fallback to mock sessions, public test keys or root login.
function main() {
  const config=parseServerConfig(process.env);
  const pool=new pg.Pool({
    connectionString:config.databaseUrl,
    ssl:{ca:config.ca,rejectUnauthorized:true},
    max:4,connectionTimeoutMillis:5000,idleTimeoutMillis:10000,
    statement_timeout:10000,
    application_name:'wifilimit-family',
  });
  pool.on('error',()=>console.error('Database connection interrupted'));
  const authenticate=createSupabaseAuthenticator({url:config.authUrl,publishableKey:config.publicKey});
  const commands=createFamilyCommands(createScopedQuery(pool));
  const handler=createFamilyHandler({authenticate,commands});
  const server=createFamilyHttpServer(handler,{allowedOrigin:config.origin});
  server.on('error',()=>{console.error('Service could not listen');process.exitCode=1;void pool.end();});
  server.listen(config.port,config.host,()=>console.log('WiFi Limit family service listening'));
  const shutdown=()=>server.close(()=>{void pool.end();});
  process.once('SIGTERM',shutdown);process.once('SIGINT',shutdown);
}
try { main(); } catch (error) {
  // Configuration errors constructed above do not include credentials.
  console.error('Family service not started. Verify dedicated database, CA and Auth settings.');
  process.exitCode=1;
}
