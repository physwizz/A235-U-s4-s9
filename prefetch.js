// Intent-driven same-origin page prefetch. Avoids data-saver and constrained connections.
(()=>{
  if(window.ZestFlags&&!window.ZestFlags.is('predictivePrefetch'))return;
  const c=navigator.connection||{};
  if(c.saveData||/^(slow-2g|2g|3g)$/.test(c.effectiveType||''))return;
  const seen=new Set(),max=3;
  const skip=/^(?:#|mailto:|tel:|javascript:)/i;
  function prefetch(a){
    if(!a||seen.size>=max||a.hasAttribute('download')||a.target==='_blank')return;
    const raw=a.getAttribute('href')||'';if(!raw||skip.test(raw))return;
    let u;try{u=new URL(raw,location.href)}catch(_){return}
    if(u.origin!==location.origin||u.pathname===location.pathname||/^\/(?:admin|api|ws)(?:\/|$)/i.test(u.pathname)||/\.(?:zip|apk|pdf|jpg|jpeg|png|webp|avif|mp4)$/i.test(u.pathname))return;
    const key=u.pathname+u.search;if(seen.has(key))return;seen.add(key);
    const link=document.createElement('link');link.rel='prefetch';link.href=u.href;link.as='document';document.head.appendChild(link);
  }
  document.addEventListener('pointerover',e=>{const a=e.target&&e.target.closest&&e.target.closest('a[href]');if(a)prefetch(a)},{passive:true});
  document.addEventListener('focusin',e=>{const a=e.target&&e.target.closest&&e.target.closest('a[href]');if(a)prefetch(a)},{passive:true});
})();
