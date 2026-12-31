// Read-only smoke test. No storage state, registration, forms, password or save.
const {chromium}=require('playwright-core');
const fs=require('node:fs');
const rows=fs.readFileSync(__dirname+'/catalog.jsonl','utf8').trim().split('\n').map(s=>JSON.parse(s));
const allowed=['emulator.tp-link.com','www.mercusys.com','static.tenda.com.cn','support.cudy.com'];
const marks={
 login:/password|senha|log in|login|sign in/i,
 setup:/setup|start|wizard|connection type|configuração rápida/i,
 clients:/clients|clientes|connected devices|dispositivos conectados/i,
 map:/network map|mapa de rede|mapa da rede/i,
 parental:/parental control|controle dos pais|controle parental/i,
 schedule:/bedtime|horário|time limits|time control|limites de tempo|agenda/i,
 profile:/profile name|perfil|add profile/i,
 paused:/paused|pausado/i,
 system:/system|sistema/i,
 wireless:/wireless|sem fio/i
};
async function inspect(browser,url){
 const context=await browser.newContext({serviceWorkers:'block',acceptDownloads:false});
 const page=await context.newPage();
 const host=new URL(url).hostname;
 const result={id:rows.findIndex(x=>x.url===url),steps:[]};
 if(!allowed.includes(host))throw Error('unexpected host');
 await context.route('**/*',route=>{
   const req=route.request(),u=new URL(req.url());
   return req.method()==='GET' && u.protocol==='https:' && u.hostname===host &&
     !['media','font'].includes(req.resourceType()) ?route.continue():route.abort();
 });
 await context.routeWebSocket('**/*',ws=>ws.close());
 async function state(action){
   await page.waitForLoadState('networkidle',{timeout:4000}).catch(()=>{});
   const parts=await Promise.all(page.frames().map(f=>f.locator('body').innerText({timeout:800}).catch(()=>'')));
   const input=await page.locator('input[type=password]:visible').count();
   const s=parts.join(' ');
   const tags=Object.keys(marks).filter(k=>marks[k].test(s));
   if(input&&!tags.includes('login'))tags.push('login');
   if(tags.length===0)result.visibleCharacters=s.trim().length;
   result.steps.push([action,tags]);
   return tags;
 }
 try{
   const res=await page.goto(url,{waitUntil:'domcontentloaded',timeout:14000});
   result.http=res?.status();
   if(!res?.ok())return;
   await page.waitForTimeout(2200);
   let tags=await state('initial');
   for(const labels of [['Advanced','Avançado'],['Parental Controls','Parental Control','Controle dos Pais','Controle Parental']]){
     if(tags.includes('login')&&!tags.includes('map'))break;
     outer:for(const f of page.frames())for(const name of labels){
       const el=f.getByText(name,{exact:true}).filter({visible:true});
       if(await el.count()!==1)continue;
       await el.click({timeout:3000});
       await page.waitForTimeout(1600);
       tags=await state(name);
       break outer;
     }
   }
 }catch(e){result.error=e.name}
 finally{console.log('DEMO '+JSON.stringify(result));await context.close()}
}
(async()=>{
 const b=await chromium.launch({executablePath:process.env.CHROME,chromiumSandbox:true});
 const pending=new Set([0,1,4,5,6,7,8,9,11,12,13,14,15,16,17,18,21,22,36,38,39,41,55,72,74,75,76,77,78,88,90,92,96,100,102,104,105,106]);
 const urls=[...new Set(rows.filter((x,i)=>process.env.REMAINING!=='yes'||pending.has(i)).map(x=>x.url))];
 for(let i=0;i<urls.length;i+=2)await Promise.all(urls.slice(i,i+2).map(u=>inspect(b,u)));
 await b.close();
})().catch(e=>{console.error(e.message.slice(0,300));process.exit(1)});
