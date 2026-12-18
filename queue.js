// Offline queue for suggestions (IndexedDB). Loaded by the pages (suggest.js) and by sw.js (Background Sync), so a
// suggestion typed without internet is kept and sent as soon as the connection is back, even if the tab is closed.
(function(g){
  const open=()=>new Promise((ok,no)=>{const r=indexedDB.open('zest-q',1);r.onupgradeneeded=()=>r.result.createObjectStore('q',{autoIncrement:true});r.onsuccess=()=>ok(r.result);r.onerror=()=>no(r.error)});
  const run=async(mode,f)=>{const db=await open();return new Promise((ok,no)=>{const t=db.transaction('q',mode);let res;try{res=f(t.objectStore('q'))}catch(e){db.close();return no(e)}t.oncomplete=()=>{db.close();ok(res&&res.result)};t.onerror=t.onabort=()=>{db.close();no(t.error)}})};
  const all=async()=>{const db=await open();return new Promise((ok,no)=>{const out=[],t=db.transaction('q'),c=t.objectStore('q').openCursor();c.onsuccess=()=>{const x=c.result;if(x){out.push({k:x.key,v:x.value});x.continue()}};t.oncomplete=()=>{db.close();ok(out)};t.onerror=()=>{db.close();no(t.error)}})};
  g.ZQ={
    add:item=>run('readwrite',s=>s.add(item)),
    all,
    del:k=>run('readwrite',s=>s.delete(k)),
    // POST every saved item to `url`. Sent (or refused for good by a 4xx) items are removed; a network error, 429 or 5xx
    // stops the run and throws, so Background Sync tries again later. Returns how many were sent.
    flush:async(url)=>{
      let n=0;
      for(const {k,v} of await all()){
        const r=await fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(v)});
        if(r.status===429||r.status>=500)throw new Error('retry later');
        await g.ZQ.del(k);if(r.ok)n++;
      }
      return n;
    }
  };
})(typeof self!=='undefined'?self:globalThis);
