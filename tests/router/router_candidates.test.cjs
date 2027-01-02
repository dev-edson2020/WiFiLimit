const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const inspect=vm.runInNewContext(fs.readFileSync('app/src/staging/assets/router/router_candidates.js','utf8'));
const fixtures=[
    ['TP-Link Archer C6 V4 221212 Router','EMULATED_MENU'],
    ['Archer C6 V4 AP','EMULATED_AP'],
    ['Huawei AX2S','SCHEDULE_GUIDE'],
    ['Intelbras W5-1200F','MODEL_GUIDE'],
    ['Huawei HG8245Q2','INVENTORY_GUIDE'],
    ['Sagemcom F-ST 3486','INVENTORY_GUIDE'],
    ['ZTE ZXHN F6645','INVENTORY_GUIDE']
];
test('Model hints expose only the scope of documentation or emulator observations',()=>{
    for(const [title,scope] of fixtures){
        assert.equal(inspect({title}),scope);
        assert.equal(inspect({title:title+' X'}),null);
    }
    for(const title of ['Archer C64','Archer C6 V4 221212 AP','EX1500','ZTE F670L','TL-WR840N','Login',null])
        assert.equal(inspect({title}),null);
    assert.equal(inspect({title:' huawei   ax2s '}),'SCHEDULE_GUIDE');
});
if(process.env.WIFI_READER && process.env.WIFI_CREATOR) {
    test('Same legacy form stays available to ZTE but refuses conflicting model on recheck',()=>{
        const {JSDOM}=require('jsdom');
        const w=new JSDOM('<title>ZTE F670L</title><footer id="page_footer">F670L</footer><img alt="ZTE"><a>English</a><a>Português</a><form action="/login"><input type="text"><input type="password"><button type="submit">Entrar</button></form>',
            {url:'http://192.168.1.1/',runScripts:'outside-only'}).window;
        w.Element.prototype.getClientRects=()=>[{}];
        Object.defineProperty(w.HTMLElement.prototype,'innerText',{get(){return this.textContent}});
        const read=w.eval(fs.readFileSync(process.env.WIFI_READER,'utf8'));
        const probe=()=>read(0,null,null,0,{mode:'probe'}).tipo;
        assert.equal(probe(),'login_nativo');
        w.document.title='Huawei HG8245Q2';
        assert.equal(probe(),'incompativel');
        w.close();
    });
    test('Android composed operations reconsider title before touching any form',()=>{
        const doc={title:'Login',querySelectorAll(){throw Error('unexpected form access')}};
        for(const path of [process.env.WIFI_READER,process.env.WIFI_CREATOR]){
            const run=vm.runInNewContext(fs.readFileSync(path,'utf8'),{document:doc});
            for(const [title] of fixtures){
                doc.title=title;
                for(const args of [[0,null,null,0,{mode:'probe'}],[0,null,null,0,{mode:'submit'}],[0],[0,{}],['test',{}]])
                    assert.deepEqual(JSON.parse(JSON.stringify(run(...args))),{tipo:'incompativel'});
            }
        }
    });
}
