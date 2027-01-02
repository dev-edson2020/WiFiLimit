// Local-only transactions for the observed disabled, same-day F670L form.
// Android starts a transaction once and subsequently supplies only its nonce.
(function create(id, request) {
    const visible = e => e && e.getClientRects().length && getComputedStyle(e).visibility==='visible';
    const one = (root,selector) => {
        const nodes=root.querySelectorAll(selector);
        return nodes.length===1 ? nodes[0] : null;
    };
    const byId=(root,key)=>one(root,'[id="'+key+'"]');
    const panel=byId(document,'ParentCtrl_container');
    const txKey=Symbol.for('controlepais.create');
    const picks=Symbol.for('controlepais.picks');
    const editKey=Symbol.for('controlepais.scheduleEdit');
    let diagnostic='ZTE_CREATE_GUARD';
    const check = (ok,reason=diagnostic) => { if (!ok) { diagnostic=reason; throw Error('invalid'); } };
    const result=tipo=>({tipo});
    const wait=()=>result('wait');
    const click=el=>{check(visible(el) && !el.disabled); el.click();};
    const days=['Time_Day_M','Time_Day_T','Time_Day_We','Time_Day_Th','Time_Day_Fri','Time_Day_Sa','Time_Day_Su'];
    const times=['StartHour','StartMin','EndHour','EndMin'];
    const normalize=name=>name.trim().normalize('NFC').toLowerCase();
    const rows=()=>{
        check(visible(panel) && visible(byId(document,'ParentCtrlBar')),'ZTE_CREATE_PANEL');
        const rows=Array.from(panel.querySelectorAll('[id^="topLine_ParentCtrl:"]'));
        check(rows.length===panel.querySelectorAll('[id^="sub_ChildId0:"]').length,'ZTE_CREATE_ROW_COUNT');
        return rows.map(row=>{
            check(visible(row) && /^topLine_ParentCtrl:\d+$/.test(row.id),'ZTE_CREATE_ROW_ID');
            const n=row.id.split(':')[1];
            const group=row.closest('.form_content');
            check(group && group.querySelectorAll('[id^="topLine_ParentCtrl:"]').length===1,'ZTE_CREATE_ROW_GROUP');
            const field=k=>{
                const node=byId(panel,k+':'+n);
                check(node && group.contains(node),'ZTE_CREATE_FIELD');
                return node;
            };
            const radio=[field('Enable0:ParentCtrl'),field('Enable1:ParentCtrl')];
            check(radio.every(r=>r.type==='radio' && row.contains(r)) && radio[0].checked!==radio[1].checked,'ZTE_CREATE_RADIO');
            const parts=Array.from({length:6},(_,i)=>field('sub_ChildId'+i).value);
            const flags=['EveryDay',...days].map(field);
            check(flags.every(box=>box.type==='checkbox'),'ZTE_CREATE_DAYS');
            const options=[...times,'FilterMode'].map(field);
            check(options.every(o=>o.tagName==='SELECT' && o.selectedOptions.length===1),'ZTE_CREATE_OPTIONS');
            const title=field('instName_ParentCtrl').textContent.trim();
            const name=field('Name:ParentCtrl').value;
            const signature=JSON.stringify([n,title,name,radio[1].checked,parts,flags.map(f=>f.checked),
                options.map(o=>[o.value,o.selectedOptions[0].textContent])]);
            const mac=parts.join('').toLowerCase();
            // Match the reader's private signature (Sunday before Monday).
            const readerSignature=JSON.stringify([mac,name,[flags[0],flags[7],...flags.slice(1,7)].map(f=>f.checked),
                options.map(o=>[o.value,o.selectedOptions[0].textContent])]);
            return {n,group,field,title,name,signature,readerSignature,parts,mac,off:radio[0].checked};
        });
    };
    const valid=r=>r.name && r.title===r.name && r.parts.every(v=>/^[a-f\d]{2}$/i.test(v)) &&
        !/^0{12}$/.test(r.mac) && !(parseInt(r.mac.slice(0,2),16)&1);
    const originals=(t,list)=>t.base.every(b=>list.some(r=>r.signature===b.signature));
    const added=t=>{
        const list=rows();
        check(originals(t,list),'ZTE_CREATE_ORIGINAL_CHANGED');
        const diff=list.filter(r=>!t.base.some(b=>b.n===r.n));
        check(diff.length===1 && list.length===t.base.length+1,'ZTE_CREATE_DRAFT_COUNT');
        return diff[0];
    };
    const disabled=r=>{
        const mode=r.field('FilterMode');
        return r.off && mode.value==='NotAllowed' &&
            mode.selectedOptions[0].textContent.trim()==='Banir Acesso à Internet';
    };
    const edited=t=>{
        const list=rows();
        check(list.length===t.base.length && t.base.filter(b=>b.n!==t.n).every(b=>list.some(r=>r.signature===b.signature)),
            'ZTE_CREATE_ORIGINAL_CHANGED');
        const matches=list.filter(r=>r.n===t.n);
        check(matches.length===1,'ZTE_CREATE_EDIT_TARGET');
        const r=matches[0];
        check(valid(r) && r.name===t.name && r.mac===t.mac && disabled(r),'ZTE_CREATE_EDIT_TARGET');
        return r;
    };
    const target=t=>t.edit ? edited(t) : added(t);
    const planned=(t,r)=>r.n===t.n && disabled(r) && r.name===t.name && r.mac===t.mac &&
        r.parts.every(v=>/^[a-f\d]{2}$/i.test(v)) && !r.field('EveryDay').checked &&
        days.every((k,i)=>r.field(k).checked===!!(t.mask&(1<<i))) &&
        times.every((k,i)=>r.field(k).selectedOptions[0].textContent.trim()===t.clock[i]);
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
    const privateHttpOrigin=()=>{
        const match=/^http:\/\/(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3})$/.exec(location.origin);
        const parts=match?.[1].split('.')||[];
        if(parts.length!==4||parts.some(n=>!/^(0|[1-9][0-9]{0,2})$/.test(n)||Number(n)>255)) return false;
        const [a,b]=parts.map(Number);
        return a===10||(a===172&&b>=16&&b<=31)||(a===192&&b===168);
    };
    const guard=()=>{
        check(privateHttpOrigin() && verifiedIdentity() && byId(document,'LogOffLnk') &&
            !Array.from(document.querySelectorAll('input[type=password]')).some(visible));
    };
    try {
        guard();
        let t=window[txKey];
        if (request?.mode==='edit') {
            const choices=window[editKey];
            delete window[editKey];
            delete window[picks];
            check(choices && Date.now()<choices.until && (!t || Date.now()>t.until),'ZTE_CREATE_EDIT_EXPIRED');
            const {ref,mask,start,end}=request;
            check([mask,start,end].every(Number.isInteger) && mask>0 && mask<=127 &&
                start>=0 && start<end && end<1440 && !(start===0 && end===1439),'ZTE_CREATE_REQUEST');
            const n=choices.refs.get(ref), list=rows();
            check(n && list.length===choices.base.length && list.every(r=>valid(r) &&
                choices.base.some(b=>b.n===r.n && b.signature===r.readerSignature && b.off===r.off)) &&
                new Set(list.map(r=>r.mac)).size===list.length,'ZTE_CREATE_EDIT_BASE');
            const matches=list.filter(r=>r.n===n);
            check(matches.length===1 && disabled(matches[0]),'ZTE_CREATE_EDIT_TARGET');
            const r=matches[0];
            const clock=[Math.floor(start/60),start%60,Math.floor(end/60),end%60].map(v=>String(v).padStart(2,'0'));
            t={id,edit:true,n,group:r.group,mac:r.mac,name:r.name,mask,clock,phase:'edit-fill',
                until:Date.now()+18000,oldSignature:r.signature,base:list.map(({n,signature})=>({n,signature}))};
            window[txKey]=t;
            setTimeout(()=>{if(window[txKey]===t)delete window[txKey];},50000);
            if (!visible(r.field('Btn_apply_ParentCtrl'))) click(r.field('instName_ParentCtrl'));
            return wait();
        }
        if (request) {
            const choices=window[picks];
            delete window[editKey];
            delete window[picks];
            check(choices && Date.now()<choices.until && (!t || Date.now()>t.until),'ZTE_CREATE_PICK_EXPIRED');
            diagnostic='ZTE_CREATE_REQUEST';
            const {ref,name,mask,start,end}=request;
            const mac=choices.map.get(ref);
            check(mac && typeof name==='string' && /^[A-Za-z0-9 _-]{1,10}$/.test(name) && name.trim()===name &&
                [mask,start,end].every(Number.isInteger) && mask>0 && mask<=127 &&
                start>=0 && start<end && end<1440 && !(start===0 && end===1439));
            diagnostic='ZTE_CREATE_BASE_MISMATCH';
            const list=rows();
            check(list.length===choices.base.length && list.every(r=>valid(r) && r.mac!==mac &&
                normalize(r.name)!==normalize(name) && choices.base.some(b=>b.n===r.n && b.mac===r.mac &&
                    b.name===r.name && b.off===r.off)));
            check(new Set(list.map(r=>r.mac)).size===list.length,'ZTE_CREATE_DUPLICATE_MAC');
            const clock=[Math.floor(start/60),start%60,Math.floor(end/60),end%60].map(v=>String(v).padStart(2,'0'));
            t={id,mac,name,mask,clock,phase:'draft',until:Date.now()+18000,
                base:list.map(({n,signature})=>({n,signature}))};
            window[txKey]=t;
            // A single write may need a longer asynchronous readback. The
            // pre-write deadline still limits any new submission.
            setTimeout(()=>{if(window[txKey]===t) delete window[txKey];},50000);
            diagnostic='ZTE_CREATE_ADD_CONTROL';
            click(byId(document,'addInstBar_ParentCtrl'));
            return wait();
        }
        check(t && t.id===id && Date.now()<t.until,'ZTE_CREATE_TX_EXPIRED');
        diagnostic='ZTE_CREATE_'+t.phase.toUpperCase();
        if (t.phase==='draft') {
            if (rows().length===t.base.length) return wait();
            const r=added(t);
            check(disabled(r),'ZTE_CREATE_DRAFT_ENABLED');
            check(!r.name,'ZTE_CREATE_DRAFT_NAME');
            check(!r.field('EveryDay').checked && !days.some(k=>r.field(k).checked),'ZTE_CREATE_DRAFT_DAYS');
            t.n=r.n;
            t.group=r.group;
            t.phase='select';
            click(one(r.field('div_Child'),'._LuQUID_SelAccessDevice'));
            return wait();
        }
        if (t.phase==='select') {
            const r=added(t);
            check(r.group===t.group && r.n===t.n && disabled(r));
            const tail=':ChildId:ParentCtrl:'+r.n;
            const box=one(r.group,'._LuQUID_AccessDeviceList[name="_LuQUID_AccessDeviceInfo'+tail+'"]');
            if (!visible(box)) return wait();
            const entries=Array.from(box.querySelectorAll('p')).filter(visible);
            if (!entries.length) return wait();
            const matches=entries.filter(p=>{
                const j=p.id.split('_').pop();
                check(/^\d+$/.test(j) && p.id==='_LuQUID_template_AccessDeviceInfo'+tail+'_'+j);
                const span=byId(p,'_LuQUID_StrMACAddress'+tail+':'+j);
                check(span?.tagName==='SPAN');
                const raw=span.textContent.trim();
                check(/^[a-f\d]{2}([:-])[a-f\d]{2}(?:\1[a-f\d]{2}){4}$/i.test(raw));
                return raw.replace(/[:-]/g,'').toLowerCase()===t.mac;
            });
            check(matches.length===1,'ZTE_CREATE_SELECTOR_MATCH');
            const p=matches[0], j=p.id.split('_').pop();
            const radio=byId(p,'_LuQUID_AccessDeviceRadio'+tail+':'+j);
            check(radio?.type==='radio' && !radio.checked);
            t.phase='fill';
            click(radio);
            return wait();
        }
        if (t.phase==='edit-fill') {
            const r=edited(t);
            check(r.group===t.group && r.signature===t.oldSignature,'ZTE_CREATE_EDIT_BASE');
            const apply=r.field('Btn_apply_ParentCtrl');
            if(!visible(apply)) return wait();
            const every=r.field('EveryDay');
            if (every.checked) click(every);
            days.forEach((key,i)=>{
                const checkbox=r.field(key);
                if (checkbox.checked!==!!(t.mask&(1<<i))) click(checkbox);
            });
            times.forEach((key,i)=>{
                const select=r.field(key);
                const options=Array.from(select.options).filter(o=>o.textContent.trim()===t.clock[i]);
                check(options.length===1 && !options[0].disabled && !select.disabled,'ZTE_CREATE_EDIT_TIME');
                options[0].selected=true;
                select.dispatchEvent(new Event('change',{bubbles:true}));
            });
            t.phase='apply';
            return wait();
        }
        if (t.phase==='fill') {
            const r=added(t);
            check(r.group===t.group && r.n===t.n && disabled(r) && !r.name);
            if (r.mac!==t.mac) return wait();
            const input=r.field('Name:ParentCtrl');
            check(!input.disabled && !input.readOnly);
            input.value=t.name;
            for (const type of ['input','change']) input.dispatchEvent(new Event(type,{bubbles:true}));
            days.forEach((key,i)=>{
                const checkbox=r.field(key);
                if (checkbox.checked!==!!(t.mask&(1<<i))) click(checkbox);
            });
            times.forEach((key,i)=>{
                const select=r.field(key);
                const options=Array.from(select.options).filter(o=>o.textContent.trim()===t.clock[i]);
                check(options.length===1 && !options[0].disabled && !select.disabled);
                options[0].selected=true;
                select.dispatchEvent(new Event('change',{bubbles:true}));
            });
            t.phase='apply';
            return wait();
        }
        if (t.phase==='apply') {
            const r=target(t);
            check(r.group===t.group && planned(t,r));
            const apply=r.field('Btn_apply_ParentCtrl');
            check(apply.value==='Aplicar' && r.field('changeArea_MACFilter').contains(apply));
            guard();
            t.phase='saved';
            t.until=Date.now()+30000;
            click(apply);
            return result('sent');
        }
        if (t.phase==='saved') {
            // After Apply, the physical router can temporarily render only
            // the original rows or replace the entire panel. This is a
            // read-only phase: wait for a complete list, never send again.
            if (!visible(panel)) return wait();
            let list;
            try { list=rows(); } catch (_) { return wait(); }
            if (list.length<t.base.length+(t.edit?0:1)) return wait();
            const r=target(t);
            if (r.title!==t.name) return wait();
            if (t.edit && r.signature===t.oldSignature && !planned(t,r)) return wait();
            check(planned(t,r));
            t.phase='away';
            click(byId(document,'localnet'));
            return wait();
        }
        if (t.phase==='away') {
            if (visible(panel)) return wait();
            const internet=byId(document,'internet');
            if (!visible(internet)) return wait();
            t.phase='internet';
            click(internet);
            return wait();
        }
        if (t.phase==='internet') {
            const button=byId(document,'parentCtrl');
            if (!visible(button)) return wait();
            t.phase='read';
            click(button);
            return wait();
        }
        check(t.phase==='read');
        if (!visible(panel)) { t.samples=0; return wait(); }
        let list;
        try { list=rows(); } catch (_) { t.samples=0; return wait(); }
        if (list.length<t.base.length+(t.edit?0:1)) { t.samples=0; return wait(); }
        const r=target(t);
        if (t.edit && r.signature===t.oldSignature && !planned(t,r)) { t.samples=0; return wait(); }
        check(valid(r) && planned(t,r));
        if (t.readSignature!==r.signature) { t.readSignature=r.signature; t.samples=0; }
        if ((t.samples=(t.samples||0)+1)<3) return wait();
        delete window[txKey];
        return result('confirmed');
    } catch (_) {
        if (window[txKey]?.id===id) delete window[txKey];
        return {tipo:'unconfirmed',reason:diagnostic};
    }
})
