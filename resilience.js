/* Project Zest resilience layer: explicit offline queue, opt-in draft recovery,
   privacy-safe settings backup, and accessible display preferences. */
(function(g){
  'use strict';
  const DB='zest-resilience',DBV=1,QUEUE='queue',DRAFTS='drafts';
  const SETTINGS=['zlang','ztheme','zlite','zcolor','zhue','zgold'];
  const A11Y=['z-a11y-contrast','z-a11y-font','z-a11y-motion'];
  const open=()=>new Promise((resolve,reject)=>{
    if(!g.indexedDB)return reject(new Error('IndexedDB unavailable'));
    const req=indexedDB.open(DB,DBV);
    req.onupgradeneeded=()=>{const db=req.result;if(!db.objectStoreNames.contains(QUEUE))db.createObjectStore(QUEUE,{keyPath:'id'});if(!db.objectStoreNames.contains(DRAFTS))db.createObjectStore(DRAFTS,{keyPath:'key'})};
    req.onsuccess=()=>resolve(req.result);req.onerror=()=>reject(req.error||new Error('Database open failed'));
  });
  const tx=(store,mode,work)=>open().then(db=>new Promise((resolve,reject)=>{
    const t=db.transaction(store,mode),s=t.objectStore(store);let result;
    try{result=work(s)}catch(e){db.close();reject(e);return}
    t.oncomplete=()=>{db.close();resolve(result&&result.result)};t.onerror=t.onabort=()=>{const e=t.error||new Error('Database transaction failed');db.close();reject(e)};
  }));
  const readAll=store=>open().then(db=>new Promise((resolve,reject)=>{const t=db.transaction(store),r=t.objectStore(store).getAll();r.onsuccess=()=>resolve(r.result||[]);t.oncomplete=()=>db.close();t.onerror=()=>{db.close();reject(t.error)}}));
  const safeJson=value=>{const s=JSON.stringify(value);if(!s||s.length>200000)throw new Error('Draft must be valid JSON under 200 KB');return JSON.parse(s)};
  const validPref=(k,v)=>{if(typeof v!=='string'||v.length>120)return false;switch(k){case'zlang':return /^(en|ar|de|es|fa|hi|id|pt|vi)$/.test(v);case'ztheme':return ['light','dark','auto'].includes(v);case'zlite':return ['on','off'].includes(v);case'zcolor':return ['teal','blue','purple','green','red','orange','gray','rom','gold'].includes(v);case'zhue':return /^-?\d{1,3}(?:\.\d{1,2})?$/.test(v);case'zgold':return ['0','1'].includes(v);case'z-a11y-contrast':case'z-a11y-motion':return ['on','off'].includes(v);case'z-a11y-font':return ['normal','large'].includes(v);default:return false}};
  const getPrefs=()=>{const out={};for(const k of SETTINGS.concat(A11Y)){try{const v=localStorage.getItem(k);if(v!==null&&validPref(k,v))out[k]=v}catch(_){}}return out};
  const applyA11y=()=>{const d=document.documentElement;try{d.dataset.zContrast=localStorage.getItem(A11Y[0])==='on'?'on':'off';d.dataset.zFont=localStorage.getItem(A11Y[1])||'normal';d.dataset.zMotion=localStorage.getItem(A11Y[2])==='off'?'off':'on'}catch(_){}};
  const api={
    version:1,
    async enqueue(payload,kind){const value=safeJson(payload),item={id:(g.crypto&&crypto.randomUUID?crypto.randomUUID():Date.now()+'-'+Math.random().toString(36).slice(2)),kind:String(kind||'draft').slice(0,40),payload:value,createdAt:Date.now()};await tx(QUEUE,'readwrite',s=>s.put(item));return item.id},
    pending:()=>readAll(QUEUE),
    async remove(id){return tx(QUEUE,'readwrite',s=>s.delete(String(id)))},
    async flush(handler){if(typeof handler!=='function')throw new TypeError('A sync handler is required');let sent=0;for(const item of await readAll(QUEUE)){const result=await handler(item);if(result===true){await api.remove(item.id);sent++}}return sent},
    async saveDraft(key,value){const k=String(key||'').slice(0,80);if(!k)throw new Error('Draft key is required');const draft={key:k,value:safeJson(value),updatedAt:Date.now()};await tx(DRAFTS,'readwrite',s=>s.put(draft));return draft.updatedAt},
    async restoreDraft(key){const db=await open();return new Promise((resolve,reject)=>{const t=db.transaction(DRAFTS),r=t.objectStore(DRAFTS).get(String(key));r.onsuccess=()=>resolve(r.result||null);t.oncomplete=()=>db.close();t.onerror=()=>{db.close();reject(t.error)}})},
    async clearDraft(key){return tx(DRAFTS,'readwrite',s=>s.delete(String(key)))},
    async drafts(){return readAll(DRAFTS)},
    async saveCrash(error){const detail={message:String(error&&error.message||error||'Unknown error').slice(0,300),at:Date.now(),page:location.pathname};try{await api.saveDraft('__last_crash__',detail)}catch(_){}return detail},
    async lastCrash(){return api.restoreDraft('__last_crash__')},
    backup(){return {format:'project-zest-settings',version:1,createdAt:new Date().toISOString(),settings:getPrefs()}},
    restoreBackup(data){if(!data||data.format!=='project-zest-settings'||data.version!==1||!data.settings||typeof data.settings!=='object'||Array.isArray(data.settings))throw new Error('Unsupported or invalid backup');const allowed=new Set(SETTINGS.concat(A11Y));for(const [k,v] of Object.entries(data.settings)){if(!allowed.has(k)||!validPref(k,v))continue;localStorage.setItem(k,v)}applyA11y();return true},
    clearLocalSettings(){for(const k of SETTINGS.concat(A11Y)){try{localStorage.removeItem(k)}catch(_){}}applyA11y()},
    accessibility(){return {contrast:localStorage.getItem(A11Y[0])==='on',font:localStorage.getItem(A11Y[1])||'normal',motion:localStorage.getItem(A11Y[2])!=='off'}},
    setAccessibility(name,value){const map={contrast:A11Y[0],font:A11Y[1],motion:A11Y[2]};if(!map[name])throw new Error('Unknown accessibility setting');const v=name==='font'?(value==='large'?'large':'normal'):(value?'on':'off');localStorage.setItem(map[name],v);applyA11y();return api.accessibility()},
    diagnostics(){return {online:navigator.onLine,serviceWorker:!!(navigator.serviceWorker&&navigator.serviceWorker.controller),indexedDB:!!g.indexedDB,storage:!!g.localStorage,secureContext:!!g.isSecureContext}}
  };
  g.ZestResilience=api;
  if(typeof document!=='undefined'){
    applyA11y();
    g.addEventListener('error',e=>{api.saveCrash(e.error||e.message).catch(()=>{})});
    g.addEventListener('unhandledrejection',e=>{api.saveCrash(e.reason).catch(()=>{})});
  }
})(typeof window!=='undefined'?window:self);
