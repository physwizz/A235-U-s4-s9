// Load optional page features after the main page has settled.
(()=>{
  const pending=[...document.querySelectorAll('script[data-lazy-src]')];
  if(!pending.length)return;
  const load=()=>{
    if(document.visibilityState==='hidden'){document.addEventListener('visibilitychange',load,{once:true});return}
    for(const old of pending){
      if(old.dataset.loaded)continue;old.dataset.loaded='1';
      const s=document.createElement('script');s.src=old.dataset.lazySrc;s.async=true;
      s.onerror=()=>{delete old.dataset.loaded};document.head.appendChild(s);
    }
  };
  if('requestIdleCallback' in window)requestIdleCallback(load,{timeout:2500});
  else window.addEventListener('load',()=>setTimeout(load,900),{once:true});
})();
