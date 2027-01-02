(function ler(etapa, editar, pendente, aplicarTema, loginAction, scan, epoch, controllerIp) {
    // Android pins the active Wi-Fi gateway and separately enforces its HTTP policy.
    // Keep this adapter independent of a preset address, rejecting public/ambiguous origins.
    const originMatch=/^http:\/\/(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3})$/.exec(location.origin);
    const parts=originMatch?.[1].split('.')||[];
    if(parts.length!==4 || parts.some(n=>!/^(0|[1-9][0-9]{0,2})$/.test(n)||Number(n)>255)) return {tipo:'bloqueado'};
    const [first,second]=parts.map(Number);
    if(!(first===10 || (first===172&&second>=16&&second<=31) || (first===192&&second===168))) return {tipo:'bloqueado'};
    const visivel = el => el.getClientRects().length > 0 &&
        getComputedStyle(el).visibility === 'visible';
    const lista = (raiz, seletor) => Array.from(raiz.querySelectorAll(seletor)).filter(visivel);
    const unica = (raiz, seletor) => {
        const itens = lista(raiz, seletor);
        return itens.length === 1 ? itens[0] : null;
    };
    // Só detecta a presença do formulário. Nunca consulta o conteúdo dos campos.
    const logoffs = document.querySelectorAll('[id="LogOffLnk"]');
    const autenticado = logoffs.length === 1 ? logoffs[0] : null;
    const painel = unica(document,'#ParentCtrl_container');
    const campoSenha = !painel ? unica(document,'input[type=password]') : null;
    // Exact observed hardware/firmware tokens; a shared private IP is not
    // proof of compatibility. Reject look-alikes, conflicting or duplicate IDs.
    const verifiedIdentity = () => {
        const footers = document.querySelectorAll('[id="page_footer"]');
        if (footers.length !== 1) return false;
        const tokens = footers[0].textContent.match(/[\p{L}\p{N}\p{M}._-]+/gu) || [];
        const models = tokens.filter(t => /^F\d{3}/i.test(t));
        const versions = tokens.filter(t => /^V9\./i.test(t));
        return models.length === 1 && models[0] === 'F670L' &&
            versions.length === 1 && versions[0] === 'V9.0.11P3N10';
    };
    // Login footer on this model can omit firmware until authentication.
    // Never identify a router solely by its private gateway or generic form.
    // Require the two public model markers observed on the F670L login.
    const verifiedLoginModel = () => {
        if (verifiedIdentity()) return true;
        const footers=document.querySelectorAll('[id="page_footer"]');
        if (footers.length!==1 || !/^(?:ZTE )?F670L$/i.test(document.title.trim())) return false;
        const tokens=footers[0].textContent.match(/[\p{L}\p{N}\p{M}._-]+/gu)||[];
        const models=tokens.filter(t=>/^F\d{3}/i.test(t));
        const versions=tokens.filter(t=>/^V\d+\./i.test(t));
        return models.length===1 && models[0]==='F670L' && versions.length===0;
    };
    const temaId = 'controlepais-neon-login';
    const limparTema = () => {
        const tema = document.getElementById(temaId);
        if (tema) tema.remove();
        for (const botao of document.querySelectorAll('.controlepais-entrar')) {
            botao.classList.remove('controlepais-entrar');
            botao.style.removeProperty('--controlepais-centralizar');
        }
        const classes = ['controlepais-neon-form','controlepais-enfeite','controlepais-campo',
            'controlepais-rotulo','controlepais-linha','controlepais-tabela','controlepais-neon-wrap','controlepais-neon-band'];
        for (const el of document.querySelectorAll('.'+classes.join(',.'))) {
            el.classList.remove(...classes);
        }
    };
    const centralizarEntrada = () => {
        const cartao = document.querySelector('.controlepais-neon-form');
        if (!cartao) return;
        const acoes = lista(cartao,'button,input[type=submit],input[type=button],a[role=button]');
        const peloNome = acoes.filter(botao=>{
            // O atributo value só é consultado em botões, nunca em campos.
            const rotulo = botao.getAttribute('aria-label') ||
                (botao.tagName==='INPUT' ? botao.getAttribute('value') : botao.textContent) || '';
            return /^(entrar|acessar|login|log in|sign in)$/i.test(rotulo.trim());
        });
        const submits = acoes.filter(botao=>botao.type==='submit');
        const botao = peloNome.length===1 ? peloNome[0] :
            peloNome.length===0 && submits.length===1 ? submits[0] : null;
        if (!botao) return;
        botao.classList.add('controlepais-entrar');
        if (typeof CSS!=='undefined' && !CSS.supports('translate','1px 0')) return;
        const a = cartao.getBoundingClientRect(), b = botao.getBoundingClientRect();
        // Centraliza pelo cartão, mesmo se o firmware pôs o botão numa célula lateral.
        if (a.width < 1 || b.width < 1 || b.width > a.width) return;
        const erro = (a.left+a.width/2)-(b.left+b.width/2);
        if (Math.abs(erro)<0.75) return;
        const anterior = parseFloat(botao.style.getPropertyValue('--controlepais-centralizar'))||0;
        botao.style.setProperty('--controlepais-centralizar', (anterior+erro).toFixed(1)+'px');
    };
    if (campoSenha && !unica(document,'#LogOffLnk') && !unica(document,'#ParentCtrlBar')) {
        // Public model markers may precede authentication, but every rule
        // operation still requires verifiedIdentity() with the exact firmware.
        if(!verifiedLoginModel()) return {tipo:'incompativel'};
        delete window[Symbol.for('controlepais.referencias')];
        delete window[Symbol.for('controlepais.scheduleEdit')];
        delete window[Symbol.for('controlepais.picks')];
        // Only an explicit native action may read or fill credentials. The usual
        // reader never reads their values. Accept one unambiguous original form only.
        if (loginAction) {
            const users = 'input[type=text],input[type=email],input:not([type])';
            const actions = 'button,input[type=submit],input[type=button],a[role=button]';
            const safe = el => el && unica(el,users) && unica(el,'input[type=password]')===campoSenha
                && !el.querySelector('iframe') && lista(el,actions).length>0;
            let form=campoSenha.closest('form');
            if (!safe(form)) {
                form=campoSenha.parentElement;
                for (let i=0;i<5 && form && form!==document.body && !safe(form);i++) form=form.parentElement;
            }
            if (!safe(form) || form===document.body || form===document.documentElement ||
                form.querySelector('input[type=password][disabled]') || (form.action && new URL(form.action,location.href).origin!==location.origin))
                return {tipo:'login_inseguro'};
            const user=unica(form,users), buttons=lista(form,actions);
            const named=buttons.filter(b=>/^(entrar|acessar|login|log in|sign in)$/i.test(
                (b.getAttribute('aria-label')||(b.tagName==='INPUT'?b.getAttribute('value'):b.textContent)||'').trim()));
            const submits=buttons.filter(b=>b.type==='submit');
            const button=named.length===1?named[0]:named.length===0&&submits.length===1?submits[0]:null;
            if (!button || (button.disabled && !['probe','native'].includes(loginAction.mode)) || user.disabled || user.readOnly || campoSenha.readOnly)
                return {tipo:'login_inseguro'};
            if (button.formAction && button.hasAttribute('formaction') &&
                new URL(button.formAction,location.href).origin!==location.origin) return {tipo:'login_inseguro'};
            // The native façade is offered only for an unambiguous two-field
            // login. Any challenge, extra interactive input or frame stays with
            // the visible vendor form; never forward credentials around it.
            const challenge = lista(document,'iframe,input[autocomplete=one-time-code],'+
                '[id*="captcha" i],[name*="captcha" i],[class*="captcha" i],'+
                '[id*="challenge" i],[name*="otp" i],[id*="otp" i],[alt*="captcha" i]').length>0;
            const extra = lista(form,'input:not([type=hidden]):not([type=submit]):not([type=button]),select,textarea')
                .some(el=>el!==user && el!==campoSenha);
            const extraText = lista(document,users+',input[type=number],input[type=tel],textarea').some(el=>el!==user);
            const nativeSafe = !challenge && !extra && !extraText;
            if (loginAction.mode==='probe') return {tipo:nativeSafe?'login_nativo':'login_inseguro'};
            if (loginAction.mode==='native') {
                if (!nativeSafe || typeof loginAction.usuario!=='string' ||
                    typeof loginAction.senha!=='string' || !loginAction.usuario || !loginAction.senha)
                    return {tipo:'login_inseguro'};
                for (const [field,value] of [[user,loginAction.usuario],[campoSenha,loginAction.senha]]) {
                    field.value=value;
                    field.dispatchEvent(new Event('input',{bubbles:true}));
                    field.dispatchEvent(new Event('change',{bubbles:true}));
                }
                if (!button.isConnected || !visivel(button) || button.disabled ||
                    user.value!==loginAction.usuario || campoSenha.value!==loginAction.senha)
                    return {tipo:'login_inseguro'};
                button.click();
                return {tipo:'login_enviado'};
            }
            if (loginAction.mode==='capture') {
                if (!user.value || !campoSenha.value) return {tipo:'login_vazio'};
                return {tipo:'login_capturado',usuario:user.value,senha:campoSenha.value};
            }
            if (loginAction.mode==='submit') {
                if (loginAction.auto && !nativeSafe) return {tipo:'login_inseguro'};
                if (typeof loginAction.usuario!=='string' || typeof loginAction.senha!=='string' ||
                    !loginAction.usuario || !loginAction.senha) return {tipo:'login_vazio'};
                // Don't overwrite anything the user has started entering.
                if (loginAction.auto && (user.value || campoSenha.value)) return {tipo:'login_editado'};
                if (!loginAction.auto && (user.value!==loginAction.usuario || campoSenha.value!==loginAction.senha))
                    return {tipo:'login_editado'};
                if (loginAction.auto) {
                    for (const [field,value] of [[user,loginAction.usuario],[campoSenha,loginAction.senha]]) {
                        field.value=value;
                        field.dispatchEvent(new Event('input',{bubbles:true}));
                        field.dispatchEvent(new Event('change',{bubbles:true}));
                    }
                    if (!button.isConnected || !visivel(button) || button.disabled ||
                        user.value!==loginAction.usuario || campoSenha.value!==loginAction.senha) return {tipo:'login_inseguro'};
                }
                button.click();
                return {tipo:'login_enviado'};
            }
            return {tipo:'login_inseguro'};
        }

        const currentTheme = document.getElementById(temaId);
        if (aplicarTema === -1 || (aplicarTema > 0 && currentTheme &&
                currentTheme.getAttribute('data-theme') !== String(Number(aplicarTema)))) limparTema();
        if (aplicarTema > 0 && !document.getElementById(temaId) && document.head) {
            // Os controles e o envio permanecem exatamente no lugar original no DOM.
            const usuario = 'input[type=text],input[type=email],input:not([type])';
            const enviar = 'button,input[type=submit],input[type=button]';
            const seguro = el => el && unica(el,usuario) && unica(el,'input[type=password]')===campoSenha
                && lista(el,enviar).length>=1 && !el.querySelector('iframe');
            let cartao = campoSenha.closest('form');
            if (!seguro(cartao)) {
                cartao = campoSenha.parentElement;
                for (let nivel=0; nivel<5 && cartao && cartao!==document.body && !seguro(cartao); nivel++)
                    cartao = cartao.parentElement;
                if (!cartao || cartao===document.body || cartao===document.documentElement || !seguro(cartao))
                    return {tipo:'login',tema:false};
            }
            cartao.classList.add('controlepais-neon-form');
            // Alinha somente as duas entradas já identificadas. Não troca a ordem ou
            // a identidade dos controles do firmware; não lê rótulos privados nem valores.
            for (const campo of [unica(cartao,usuario),campoSenha]) {
                if (!campo) continue;
                campo.classList.add('controlepais-campo');
                for (const rotulo of campo.labels || [])
                    if (cartao.contains(rotulo)) rotulo.classList.add('controlepais-rotulo');
                const linha = campo.closest('tr'), tabela = campo.closest('table');
                if (linha && tabela && cartao.contains(tabela) &&
                    lista(linha,usuario+',input[type=password],button,select,textarea,input[type=button],input[type=submit]').length===1) {
                    linha.classList.add('controlepais-linha');
                    tabela.classList.add('controlepais-tabela');
                }
            }
            // Whole-page Pure Neon surface: legacy ZTE layouts put a white
            // background on wrapper tables/divs rather than on the body.
            // Don't move controls, change actions, or remove warnings.
            const protectedUi = 'a,button,input,select,textarea,iframe,[role=alert],[aria-live],'+
                '[role=status],[class*="error" i],[class*="warning" i],[class*="alert" i],'+
                '[id*="error" i],[id*="warning" i],[id*="alert" i]';
            const protectedBlock = el => el.matches(protectedUi) || !!el.querySelector(protectedUi);
            const cardRect = cartao.getBoundingClientRect();
            for (let wrap=cartao.parentElement; wrap && wrap!==document.body && wrap!==document.documentElement;
                    wrap=wrap.parentElement) {
                wrap.classList.add('controlepais-neon-wrap');
            }
            // Only known duplicate branding/footer chrome may be hidden. A
            // header containing an action, live notice or error stays intact.
            const chrome = 'header,footer,#page_footer,#header,#page_header,#pageHeader,'+
                '#loginHeader,#login_header,#loginBanner,#login_banner,#topHeader,#top_banner,'+
                '.login-header,.login-banner';
            for (const bloco of document.querySelectorAll(chrome)) {
                if (bloco.contains(cartao) || cartao.contains(bloco)) continue;
                if (protectedBlock(bloco)) {
                    // Preserve actions/alerts and recolor only the wrapper.
                    if (!bloco.matches('[role=alert],[aria-live],[role=status]'))
                        bloco.classList.add('controlepais-neon-band');
                } else bloco.classList.add('controlepais-enfeite');
            }
            // Unidentified empty/decorative top bands are recolored, never
            // hidden. This also handles old table-based firmware headers.
            for (let anchor=cartao; anchor && anchor!==document.body; anchor=anchor.parentElement) {
                if (!anchor.parentElement) break;
                for (const sibling of anchor.parentElement.children) {
                    if (sibling===anchor || protectedBlock(sibling) || !visivel(sibling)) continue;
                    const bounds=sibling.getBoundingClientRect();
                    if (bounds.height>0 && bounds.bottom<=cardRect.top+2 &&
                        !sibling.classList.contains('controlepais-enfeite')) {
                        sibling.classList.add('controlepais-neon-band');
                    }
                }
            }
            const style = document.createElement('style');
            style.id = temaId;
            style.setAttribute('data-theme',String(Number(aplicarTema)));
            style.textContent = [
                'html,body{background:#030406!important;background-image:none!important;color:#f8fbff!important;color-scheme:dark}',
                'body{margin:0!important;min-width:0!important;min-height:100vh!important;overflow-x:hidden!important;box-sizing:border-box!important}',
                '.controlepais-neon-wrap,.controlepais-neon-band{background:transparent!important;background-image:none!important;max-width:100%!important;min-width:0!important;box-shadow:none!important;border-color:transparent!important;box-sizing:border-box!important}',
                '.controlepais-neon-band{color:#aab7c8!important}',
                '.controlepais-enfeite{display:none!important}',
                '.controlepais-neon-form{box-sizing:border-box!important;float:none!important;',
                'width:calc(100% - 12px)!important;max-width:360px!important;min-width:0!important;',
                'height:auto!important;margin:14px auto 20px!important;padding:24px 18px!important;',
                'background:#0d131c!important;color:#f8fbff!important;border:1px solid #1d2632!important;',
                'border-radius:19px!important;box-shadow:0 8px 24px #0003;font-family:system-ui,sans-serif!important}',
                '.controlepais-neon-form table,.controlepais-neon-form td{background-color:transparent!important}',
                '.controlepais-neon-form table{max-width:100%!important;min-width:0!important}',
                '.controlepais-tabela,.controlepais-tabela > tbody{display:block!important;width:100%!important}',
                '.controlepais-linha{display:block!important;width:100%!important}',
                '.controlepais-linha > td,.controlepais-linha > th{display:block!important;width:100%!important;',
                'text-align:left!important;padding:0!important;box-sizing:border-box!important}',
                '.controlepais-neon-form .controlepais-rotulo{display:block!important;text-align:left!important;float:none!important}',
                '.controlepais-neon-form .controlepais-campo{display:block!important;float:none!important;width:100%!important;',
                'margin:6px 0 14px!important}',
                '.controlepais-neon-form label{color:#aab7c8!important;font-size:14px!important;font-weight:600!important}',
                '.controlepais-neon-form input[type=text],.controlepais-neon-form input[type=email],',
                '.controlepais-neon-form input:not([type]),.controlepais-neon-form input[type=password]{',
                'box-sizing:border-box!important;max-width:100%!important;min-width:0!important;',
                'min-height:48px!important;padding:10px 12px!important;background:#141e2e!important;',
                'color:#f8fbff!important;border:1px solid #3c4b5d!important;border-radius:12px!important;',
                'font-size:16px!important}',
                '.controlepais-neon-form button[type=submit],.controlepais-neon-form button:not([type]),',
                '.controlepais-neon-form input[type=submit],.controlepais-neon-form .controlepais-entrar{',
                'background:#1687ff!important;color:#04111f!important;border:0!important;',
                'border-radius:12px!important;min-height:48px!important;padding:10px 15px!important;font-weight:700!important}',
                '.controlepais-neon-form .controlepais-entrar{display:block!important;margin-inline:auto!important;',
                'min-width:min(128px,calc(100vw - 72px))!important;text-align:center!important;translate:var(--controlepais-centralizar,0px) 0!important}',
                '.controlepais-neon-form input:focus-visible,.controlepais-neon-form button:focus-visible',
                '{outline:2px solid #1687ff!important;outline-offset:2px}'
            ].join(' ');
            if (aplicarTema === 2) {
                style.textContent = style.textContent
                    .split('#f8fbff').join('#10233e').split('#030406').join('#f8fbff')
                    .split('#0d131c').join('#edf3f9').split('#141e2e').join('#ffffff')
                    .split('#aab7c8').join('#52647b').split('#1d2632').join('#dce5f1')
                    .split('#3c4b5d').join('#9ba8b9').split('#1687ff').join('#0869ee')
                    .split('#04111f').join('#ffffff').split('color-scheme:dark').join('color-scheme:light');
            }
            document.head.appendChild(style);
        }
        if (document.getElementById(temaId)) centralizarEntrada();
        return {tipo:'login',tema:!!document.getElementById(temaId)};
    }
    if (loginAction) return {tipo:'login_inseguro'};
    if (document.getElementById(temaId)) limparTema();
    if (campoSenha) return {tipo:'aguarde'};
    const rodape = document.querySelector('#page_footer');
    if (!verifiedIdentity()) {
        // Cancel volatile selections whenever identity evidence changes.
        delete window[Symbol.for('controlepais.clientes')];
        delete window[Symbol.for('controlepais.picks')];
        delete window[Symbol.for('controlepais.referencias')];
        return autenticado && rodape && rodape.textContent.trim() ? {tipo:'incompativel'} : {tipo:'aguarde'};
    }

    // Opt-in, read-only traversal. Keep identities inside this document for one short scan.
    const scanKey = Symbol.for('controlepais.clientes');
    const snapshot = window[scanKey];
    const activeScan = scan && snapshot && snapshot.id === scan && Date.now() < snapshot.until &&
        autenticado && !editar && !pendente && !lista(document,'input[type=password]').length;
    if (scan && etapa >= 10 && !editar && !pendente) {
        const stop = () => { delete window[scanKey]; return {tipo:'semClientes'}; };
        if (!autenticado || lista(document,'input[type=password]').length ||
            !verifiedIdentity()) return stop();
        const next = numero => ({tipo:'passo',numero});
        const wait = {tipo:'aguarde'};
        const open = (selector,number) => {
            const el = unica(document,selector);
            if (!el) return wait;
            el.click();
            return next(number);
        };
        if (etapa===10) {
            if (!unica(document,'#localnet') && !unica(document,'[aria-label="Abrir Menu"],[title="Abrir Menu"]')) return wait;
            const state = {id:scan,until:Date.now()+30000,rows:[]};
            window[scanKey]=state;
            setTimeout(()=>{ if(window[scanKey]===state) delete window[scanKey]; },30000);
            return unica(document,'#localnet') ? open('#localnet',12) :
                open('[aria-label="Abrir Menu"],[title="Abrir Menu"]',11);
        }
        if (!activeScan) return stop();
        if (etapa===11) return open('#localnet',12);
        if (etapa===12) {
            // On the real F670L, opening Rede local already selects Estado.
            // Clicking Estado again leaves the old expanded DOM visible briefly,
            // then replaces it with collapsed sections. Do not cause that reload.
            if (!painel && unica(document,'#Wlan_ClientStatBar') && unica(document,'#LANDevsBar'))
                return next(13);
            if (!snapshot.localStatusWaitAt) snapshot.localStatusWaitAt=Date.now();
            if (Date.now()-snapshot.localStatusWaitAt<1200) return wait;
            return open('#localNetStatus',13);
        }
        const wifi = etapa<=14;
        const section = wifi ? 'Wlan_ClientStat' : 'LANDevs';
        const box = unica(document,'#'+section+'_container');
        // Empty or delayed sections must not erase the other transport.
        // Never create a pick or associate a rule from a partial inventory.
        if (snapshot.section!==section) {
            snapshot.section=section;
            snapshot.started=Date.now();
            snapshot.last=null;
            snapshot.sampleBox=null;
            snapshot.openBar=null;
            snapshot.openAttempts=0;
        }
        // Physical F670L can populate the WLAN table after the initial 2.6 s
        // window. Give both sections time to settle, without claiming an empty
        // table is complete or relaxing the three identical-sample check.
        if (Date.now()-snapshot.started>=6000) {
            snapshot.partial=true;
            snapshot.last=null;
            if (wifi) return next(15);
            snapshot.done=true;
            return next(0);
        }
        const bar=unica(document,'#'+section+'Bar');
        // Reopen only a collapsed section, and recover if the router replaces
        // the DOM after a late AJAX response. Never toggle an expanded bar.
        const ensureOpen=()=>{
            if (!bar || painel || box || bar.getAttribute('aria-expanded')==='true') return;
            if (snapshot.openBar!==bar) {
                snapshot.openBar=bar;
                snapshot.openAttempts=0;
            }
            if (snapshot.openAttempts<2 &&
                (!snapshot.openAttempts || Date.now()-snapshot.lastOpen>=1000)) {
                snapshot.openAttempts++;
                snapshot.lastOpen=Date.now();
                bar.click();
            }
        };
        if (etapa===13 || etapa===15) {
            if (!bar && !box) return wait;
            ensureOpen();
            return next(etapa+1);
        }
        if (!box || painel) {
            snapshot.last=null;
            snapshot.sampleBox=null;
            ensureOpen();
            return wait;
        }
        const prefix = 'template_'+section+'_';
        const rows = lista(box,'div[id^="'+prefix+'"]');
        if (!rows.length || rows.length>128) {
            snapshot.last=null;
            snapshot.sampleBox=null;
            return wait;
        }
        const batch=[];
        for (const row of rows) {
            const index=row.id.slice(prefix.length);
            if (!/^\d+$/.test(index)) { snapshot.partial=true; continue; }
            const field = key => {
                const id=key+(wifi ? ':' : ':LANDevs:')+index;
                const spans=box.querySelectorAll('span[id="'+id+'"]');
                return spans.length===1 && row.contains(spans[0]) ? spans[0].textContent.trim() : null;
            };
            const raw=field('MACAddress');
            const host=field('HostName'), alias=field('AliasName'), ip=field('IPAddress');
            if (!raw || !/^[a-f\d]{2}([:-])[a-f\d]{2}(?:\1[a-f\d]{2}){4}$/i.test(raw)) { snapshot.partial=true; continue; }
            const mac=raw.replace(/[:-]/g,'').toLowerCase();
            if (mac==='000000000000' || (parseInt(mac.slice(0,2),16)&1)) { snapshot.partial=true; continue; }
            const valid=ip && ip.split('.').length===4 &&
                ip.split('.').every(o=>/^(0|[1-9]\d{0,2})$/.test(o) && +o<=255) &&
                +ip.split('.')[0]>0 && +ip.split('.')[0]<224 && +ip.split('.')[0]!==127;
            // SSID1/SSID5 and LAN2 are interface labels, not device names.
            const clean=v=>String(v||'').replace(/[\x00-\x1f\u202a-\u202e\u2066-\u2069]/g,'').trim().slice(0,64);
            const meaningful=v=>v && !/^(-+|N\/A|unknown|null|aparelho|device|desconhecido|(?:SSID|WLAN|LAN)[\s_-]*\d+)$/i.test(v);
            const name=[clean(host),clean(alias)].find(meaningful) || 'Desconhecido';
            batch.push({mac,nome:name,
                ip:valid ? ip : '',rede:wifi ? 'Wi-Fi' : 'LAN'});
        }
        const sample=JSON.stringify(batch);
        if (snapshot.last!==sample || snapshot.sampleBox!==box) {
            snapshot.last=sample;
            snapshot.sampleBox=box;
            snapshot.sampleSince=Date.now();
            snapshot.count=1;
            return wait;
        }
        // Three rapid polls can still sample the old table during real AJAX
        // replacement. Require the same actual container and rows to persist.
        if (++snapshot.count<3 || Date.now()-snapshot.sampleSince<750) return wait;
        snapshot.rows.push(...batch);
        snapshot.last=null;
        if (wifi) return next(15);
        snapshot.done=true;
        return next(0);
    }
    const withClients = (result,details) => {
        // Native UI must not show editable/current rules or save login without
        // a unique authenticated-session marker on the compatible device.
        result.identidadeConfirmada = !!autenticado && verifiedIdentity();
        if(result.identidadeConfirmada) {
            result.hardware='F670L';
            result.firmware='V9.0.11P3N10';
            // Mobile firmware can hide the authenticated header with CSS.
            // The clock's DOM text may still be current; never read form values.
            const clocks=document.querySelectorAll('[id="timeArea"]');
            const time=clocks.length===1?clocks[0]:null;
            const wall=time?.textContent.trim().match(/^Hora atual:\s*(\d{4}-\d{2}-\d{2}T\d{2}:\d{2})(?::\d{2})?$/);
            if (wall) result.routerClock=wall[1];
        }
        if (!activeScan || !snapshot.done || !result.identidadeConfirmada) return result;
        const unique = new Map();
        for (const item of snapshot.rows) {
            const prior=unique.get(item.mac);
            if (prior && JSON.stringify(prior)!==JSON.stringify(item)) {
                snapshot.partial=true;
                unique.set(item.mac,{mac:item.mac,nome:'Aparelho',ip:'',rede:prior.rede===item.rede?item.rede:'Wi-Fi / LAN'});
                continue;
            }
            unique.set(item.mac,item);
        }
        const clients=Array.from(unique.values());
        // A connected controller must be present exactly once in the WLAN inventory.
        // If its independently observed IPv4 is absent or ambiguous, the router
        // list is not complete enough to grant new-device creation references.
        if (controllerIp !== undefined) {
            const matches=clients.filter(c=>controllerIp && c.ip===controllerIp);
            result.controllerSeen=matches.length===1 && matches[0].rede==='Wi-Fi';
            if (!result.controllerSeen) snapshot.partial=true;
        }
        if (snapshot.partial || details.some(d=>!d) ||
            painel.querySelectorAll('[id^="sub_ChildId0:"]').length!==details.length) {
            delete window[Symbol.for('controlepais.picks')];
            result.parcial=true;
            result.clientes=clients.map(({mac,nome,ip,rede})=>({
                nome,rede,regra:-2,ip:ip && clients.some(c=>c.mac!==mac && c.ip===ip)?'':ip
            }));
            return result;
        }
        // Only opaque, short-lived selection references leave the document.
        const picks=Symbol.for('controlepais.picks');
        if (!snapshot.choices) {
            // A real user needs time to enter the name and choose a schedule.
            // The opaque pick stays local, and create rechecks all existing
            // rules plus the target in the official selector before any save.
            const choices={until:Date.now()+180000,map:new Map(),base:details.map((d,i)=>({
                n:d.titulo.id.split(':').pop(),mac:d.vinculo,name:result.regras[i].nome,
                off:result.regras[i].estado==='desligado'
            }))};
            snapshot.choices=choices;
            window[picks]=choices;
            setTimeout(()=>{if(window[picks]===choices) delete window[picks];},181000);
        }
        const choices=snapshot.choices;
        result.clientes=clients.map(({mac,nome,ip,rede})=>{
            const matches=details.flatMap((d,i)=>d.vinculo===mac ? [i] : []);
            const conflict=ip && clients.some(c=>c.mac!==mac && c.ip===ip);
            const ambiguous=conflict || matches.length>1 || clients.some(c=>c.mac!==mac && c.nome===nome && (!ip || !c.ip));
            const regra=ambiguous ? -2 : matches.length ? matches[0] : -1;
            // A rule name is user-chosen and is only borrowed after a unique
            // verified MAC association; never infer it from SSID or IP.
            const displayName=regra>=0 ? result.regras[regra].nome : nome;
            const client={nome:displayName,ip:conflict?'':ip,rede,regra};
            if (regra===-1) {
                let ref=Array.from(choices.map.keys()).find(k=>choices.map.get(k)===mac);
                if (!ref) {
                    ref=Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-');
                    choices.map.set(ref,mac);
                }
                client.pick=ref;
            }
            return client;
        });
        return result;
    };

    // Retorno ou atualização: abandonar a lista antiga pelo menu, sem recarregar a raiz.
    if (etapa < 0) {
        if (!autenticado) return {tipo:'aguarde'};
        const homeReady = !painel && document.body.innerText.includes('Dispositivos WLAN');
        if (homeReady && (etapa===-3 || etapa===-1))
            return {tipo:'passo', numero:0};
        const inicio = unica(document,'#homePage');
        const abrir = unica(document,'[aria-label="Abrir Menu"],[title="Abrir Menu"]');
        if (etapa === -3 && inicio) {
            inicio.click();
            return {tipo:'passo', numero:-1};
        }
        if (etapa === -3 && abrir) {
            abrir.click();
            return {tipo:'passo', numero:-2};
        }
        if (etapa === -2 && inicio) {
            inicio.click();
            return {tipo:'passo', numero:-1};
        }
        // O painel pode ignorar o primeiro clique enquanto conclui o Ajax.
        // Só avançar quando a seção anterior tiver saído da tela.
        return {tipo:'aguarde'};
    }
    if (painel && unica(document,'#ParentCtrlBar')) {
        const linhas = lista(painel,'[id^="topLine_ParentCtrl:"]');
        const ids = new Set();
        const regras = linhas.map(linha => {
            const n = linha.id.slice('topLine_ParentCtrl:'.length);
            if (!/^\d+$/.test(n) || ids.has(n)) return null;
            ids.add(n);
            const titulo = unica(linha,'[id="instName_ParentCtrl:'+n+'"]');
            const nome = titulo && titulo.textContent.trim();
            if (!nome) return null;
            const opcao = valor => unica(linha,'input[type=radio][id="Enable'+valor+':ParentCtrl:'+n+'"]');
            const sim = opcao(1), nao = opcao(0);
            const estado = sim && nao && sim.checked !== nao.checked ?
                (sim.checked ? 'ligado' : 'desligado') : 'incerto';
            // Ação pode estar no detalhe recolhido. Não inferir pelo nome ou posição.
            const modos = painel.querySelectorAll('select[id="FilterMode:'+n+'"]');
            const selecionada = modos.length === 1 && modos[0].selectedOptions.length === 1
                ? modos[0].selectedOptions[0].textContent.trim() : '';
            const tipo = selecionada === 'Banir Acesso à Internet' ? 'internet' :
                ['URL Lista Negra','URL Lista Branca'].includes(selecionada) ? 'sites' : 'desconhecido';
            return {nome, estado, tipo};
        });
        if (regras.includes(null)) return {tipo:'ambiguo'};
        if (!regras.length) {
            // O título e "Criar Novo Item" aparecem antes das linhas. Não apagar
            // referências de uma operação por causa desse quadro intermediário.
            return painel.innerText.includes('Criar Novo Item') ? withClients({tipo:'lista',regras:[]},[]) : {tipo:'aguarde'};
        }
        for (const regra of regras) {
            regra.duplicada = regras.some(r => r !== regra && r.nome === regra.nome);
        }
        // Vínculo e política nunca saem do documento. O Android só recebe uma
        // referência aleatória válida enquanto esse documento existir.
        const chave = Symbol.for('controlepais.referencias');
        if (!window[chave]) {
            let anteriores = new Map();
            window[chave] = (assinaturas,pendente) => {
                const atuais = new Map();
                const refs = assinaturas.map(a => {
                    if (!a) return '';
                    const ref = anteriores.get(a) ||
                        Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-');
                    atuais.set(a,ref);
                    return ref;
                });
                // Durante a montagem parcial, retenha a última identidade até
                // a consulta terminar. Só as linhas atuais recebem referências.
                if (pendente) for (const [a,ref] of anteriores) {
                    if (ref===pendente) atuais.set(a,ref);
                }
                anteriores = atuais;
                return refs;
            };
        }
        const detalhes = linhas.map((linha,i) => {
            const n = linha.id.split(':').pop();
            const grupo = linha.closest('.form_content');
            if (!grupo || grupo.querySelectorAll('[id^="topLine_ParentCtrl:"]').length!==1 ||
                grupo.querySelectorAll('[id^="Btn_apply_ParentCtrl:"]').length!==1) return null;
            const campo = k => {
                const itens = painel.querySelectorAll('[id="'+k+':'+n+'"]');
                return itens.length===1 && grupo.contains(itens[0]) ? itens[0] : null;
            };
            const partes = Array.from({length:6},(_,j)=>campo('sub_ChildId'+j));
            if (partes.some(p=>!p || !/^[a-f0-9]{2}$/i.test(p.value))) return null;
            const vinculo = partes.map(p=>p.value.toLowerCase()).join('');
            if (/^(0{12}|f{12})$/.test(vinculo)) return null;
            const dias = ['EveryDay','Time_Day_Su','Time_Day_M','Time_Day_T','Time_Day_We',
                'Time_Day_Th','Time_Day_Fri','Time_Day_Sa'].map(campo);
            const tempos = ['StartHour','StartMin','EndHour','EndMin','FilterMode'].map(campo);
            const aplicar = campo('Btn_apply_ParentCtrl');
            const area = campo('changeArea_MACFilter');
            const nome = campo('Name:ParentCtrl');
            const titulo = campo('instName_ParentCtrl');
            if (!area || !aplicar || !area.contains(aplicar) || aplicar.value!=='Aplicar' ||
                !nome || nome.value!==regras[i].nome || !titulo || !linha.contains(titulo) ||
                dias.some(d=>!d || d.type!=='checkbox') ||
                tempos.some(t=>!t || !t.selectedOptions || t.selectedOptions.length!==1)) return null;
            const assinatura = JSON.stringify([vinculo,nome.value,dias.map(d=>d.checked),
                tempos.map(t=>[t.value,t.selectedOptions[0].textContent])]);
            // Only export a coarse classification; never MAC, days/times or the
            // router's clock. A schedule is not proof of a current block.
            let periodo = 'incerto', codigoPeriodo = 'FORMATO';
            const digitos = tempos.slice(0,4).map(t=>t.selectedOptions[0].textContent.trim());
            if (digitos.every(t=>/^\d{1,2}$/.test(t))) {
                const [hi,mi,hf,mf] = digitos.map(Number);
                const diasMarcados = dias.slice(1).filter(d=>d.checked).length;
                const inicio = hi*60+mi, fim = hf*60+mf;
                const faixaValida = hi<=23 && mi<=59 && hf<=24 && mf<=59 && (hf!==24 || mf===0);
                if (!faixaValida) codigoPeriodo = 'FAIXA';
                else if (inicio===fim) codigoPeriodo = 'EXTREMOS_IGUAIS';
                else if (!diasMarcados) codigoPeriodo = dias[0].checked ? 'TODOS_SEM_MARCAS' : 'SEM_DIAS';
                else {
                    const todos = dias[0].checked && diasMarcados===7;
                    // A 24:00 endpoint explicitly covers the entire day. A
                    // firmware-dependent 23:59 endpoint stays scheduled.
                    periodo = todos && inicio===0 && fim===1440 ? 'integral' : 'agendado';
                    codigoPeriodo = periodo==='integral' ? 'INTEGRAL' : 'AGENDADO';
                }
            }
            // Diagnostic classifications contain neither individual days nor actual times.
            return {vinculo,assinatura,aplicar,titulo,grupo,periodo,codigoPeriodo,
                modo:tempos[4].value};
        });
        const refs = window[chave](detalhes.map((d,i)=>{
            if (!d || detalhes.some(outro=>!outro) ||
                detalhes.filter(outro=>outro.vinculo===d.vinculo).length!==1 ||
                regras[i].duplicada || regras[i].tipo!=='internet' || regras[i].estado==='incerto') return '';
            return d.assinatura;
        }),pendente);
        const editKey=Symbol.for('controlepais.scheduleEdit');
        const editAllowed=!editar && !!autenticado && verifiedIdentity() &&
            !lista(document,'input[type=password]').length && detalhes.every(d=>!!d) &&
            painel.querySelectorAll('[id^="sub_ChildId0:"]').length===detalhes.length &&
            new Set(detalhes.map(d=>d.vinculo)).size===detalhes.length;
        const editRefs=new Map();
        regras.forEach((r,i)=>{
            r.ref=refs[i];
            r.periodo = refs[i] && detalhes[i] ? detalhes[i].periodo : 'incerto';
            r.periodoCodigo = refs[i] && detalhes[i] ? detalhes[i].codigoPeriodo : 'SEM_REFERENCIA';
            // Only a confirmed, disabled and unique existing Internet rule
            // can receive an opaque edit reference. Never expose its MAC.
            r.scheduleEditable = !!(editAllowed && r.ref && r.estado==='desligado' &&
                r.tipo==='internet' && detalhes[i]?.modo==='NotAllowed');
            if (r.scheduleEditable) editRefs.set(r.ref,detalhes[i].titulo.id.split(':').pop());
        });
        if (editAllowed) window[editKey]={until:Date.now()+180000,refs:editRefs,
            base:detalhes.map((d,i)=>({n:d.titulo.id.split(':').pop(),signature:d.assinatura,off:regras[i].estado==='desligado'}))};
        else delete window[editKey];
        if (editar) {
            const falha = {tipo:'mudou'};
            if (!autenticado || !visivel(autenticado) || lista(document,'input[type=password]').length ||
                !editar.ref || refs.filter(ref=>ref===editar.ref).length!==1) return falha;
            const i = refs.indexOf(editar.ref), alvo = regras[i], d = detalhes[i];
            if (alvo.estado!==editar.esperado || alvo.tipo!=='internet' ||
                !['ligado','desligado'].includes(alvo.estado)) return falha;
            if (editar.fase==='abrir') {
                if (!visivel(d.aplicar)) d.titulo.click();
                return {tipo:'aberto'};
            }
            if (editar.fase==='pronto')
                return {tipo:visivel(d.aplicar) && !d.aplicar.disabled ? 'pronto' : 'aguarde'};
            if (editar.fase!=='aplicar' || !visivel(d.aplicar) || d.aplicar.disabled) return falha;
            const radio = estado => unica(linhas[i],estado==='ligado' ?
                'input[type=radio][id^="Enable1:ParentCtrl:"]' : 'input[type=radio][id^="Enable0:ParentCtrl:"]');
            const antigo = radio(alvo.estado);
            const novo = radio(alvo.estado==='ligado'?'desligado':'ligado');
            if (!novo || !antigo || novo.disabled || !antigo.checked || novo.checked) return falha;
            novo.click();
            if (!novo.checked || antigo.checked || !d.aplicar.isConnected ||
                !d.grupo.contains(d.aplicar) || !visivel(d.aplicar) || d.aplicar.disabled) return falha;
            const conferido = ler(0);
            if (conferido.tipo!=='lista' || !conferido.regras[i] || conferido.regras[i].ref!==editar.ref ||
                conferido.regras[i].estado===alvo.estado || !visivel(autenticado) ||
                lista(document,'input[type=password]').length) return falha;
            d.aplicar.click();
            return {tipo:'enviado'};
        }
        return withClients({tipo:'lista', regras},detalhes);
    }
    if (editar) return {tipo:'mudou'};
    // Apenas ações de navegação observadas no painel. Não clicar nos controles de regras.
    if (!document.getElementById('LogOffLnk')) return {tipo:'aguarde'};
    const alvo = unica(document,'#parentCtrl');
    const internet = unica(document,'#internet');
    const menu = unica(document,'[aria-label="Abrir Menu"],[title="Abrir Menu"]');
    if (alvo && etapa < 3) { alvo.click(); return {tipo:'passo', numero:3}; }
    if (internet && etapa < 2) { internet.click(); return {tipo:'passo', numero:2}; }
    if (menu && etapa < 1) { menu.click(); return {tipo:'passo', numero:1}; }
    return {tipo:'aguarde'};
})
