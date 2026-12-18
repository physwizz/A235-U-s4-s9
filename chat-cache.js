// Small IndexedDB LRU for recently viewed chat media. Gracefully unavailable in private/restricted contexts.
(()=>{
  const DB='zest-chat-media',STORE='media',MAX_ITEMS=20,MAX_CHARS=12*1024*1024;
  let opening;
  const open=()=>{
    if(!('indexedDB'in window))return Promise.resolve(null);
    if(opening)return opening;
    opening=new Promise(resolve=>{let req;try{req=indexedDB.open(DB,1)}catch(_){resolve(null);return}
      req.onupgradeneeded=()=>{const db=req.result;if(!db.objectStoreNames.contains(STORE))db.createObjectStore(STORE,{keyPath:'id'})};
      req.onsuccess=()=>resolve(req.result);req.onerror=req.onblocked=()=>resolve(null);
    });return opening;
  };
  const run=async(mode,fn)=>{const db=await open();if(!db)return null;return new Promise(resolve=>{try{const tx=db.transaction(STORE,mode),s=tx.objectStore(STORE);let value=null;fn(s,v=>value=v);tx.oncomplete=()=>resolve(value);tx.onerror=tx.onabort=()=>resolve(null)}catch(_){resolve(null)}})};
  const get=async id=>{const row=await run('readwrite',(s,set)=>{const r=s.get(String(id));r.onsuccess=()=>{const value=r.result||null;if(value){value.at=Date.now();s.put(value)}set(value)}});return row&&typeof row.url==='string'?row.url:null};
  const put=async(id,url)=>{
    if(typeof url!=='string'||url.length>1024*1024)return false;
    return run('readwrite',(s,set)=>{const r=s.getAll();r.onsuccess=()=>{const rows=(r.result||[]).filter(x=>x.id!==String(id));rows.push({id:String(id),url,at:Date.now()});rows.sort((a,b)=>a.at-b.at);let total=0,keep=[];for(let i=rows.length-1;i>=0&&keep.length<MAX_ITEMS;i--){const x=rows[i];if(total+x.url.length>MAX_CHARS)continue;total+=x.url.length;keep.push(x)}s.clear();for(const x of keep)s.put(x);set(true)}});
  };
  window.ZestChatCache={get,put};
})();
