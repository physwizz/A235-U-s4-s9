if('serviceWorker' in navigator){
  // a new worker waits. If it is ready right after the page opened and the visitor has not touched anything yet, it is applied
  // automatically (one reload, nothing to lose). Otherwise the visitor gets an "Update" button, so nobody is interrupted mid-use.
  const had=!!navigator.serviceWorker.controller;let shown=false,reloading=false,touched=false;const t0=Date.now();
  if(typeof addEventListener==='function')['pointerdown','keydown','touchstart','input','wheel'].forEach(ev=>addEventListener(ev,()=>{touched=true},{capture:true,passive:true,once:true}));
  const quiet=()=>!touched&&Date.now()-t0<8000&&document.visibilityState==='visible';
  function apply(w){if(!w||reloading)return;try{w.postMessage('skip-waiting')}catch(_){}}
  const T={en:['A new version is available.','Update','Close'],ar:['فيه نسخة جديدة من الموقع.','تحديث','إغلاق'],id:['Versi baru tersedia.','Perbarui','Tutup'],fa:['نسخه جدید در دسترس است.','به‌روزرسانی','بستن'],de:['Eine neue Version ist verfügbar.','Aktualisieren','Schließen'],es:['Hay una nueva versión disponible.','Actualizar','Cerrar'],pt:['Há uma nova versão disponível.','Atualizar','Fechar'],hi:['नया संस्करण उपलब्ध है।','अपडेट करें','बंद करें'],vi:['Đã có phiên bản mới.','Cập nhật','Đóng'],zh:['有新版本可用。','更新','关闭']};
  const t=()=>T[document.documentElement.lang]||T.en;
  function offer(w){
    if(shown||!w)return;shown=true;
    const d=document.createElement('div');d.className='ztoast';d.setAttribute('role','status');
    const m=document.createElement('span');m.textContent=t()[0];
    const b=document.createElement('button');b.type='button';b.textContent=t()[1];b.onclick=()=>{b.disabled=true;w.postMessage('skip-waiting')};
    const x=document.createElement('button');x.type='button';x.className='x';x.setAttribute('aria-label',t()[2]);x.textContent='\u00d7';x.onclick=()=>d.remove();
    d.append(m,b,x);document.body.appendChild(d);
  }
  navigator.serviceWorker.register('sw.js').then(reg=>{
    const ready=w=>{if(quiet())apply(w);else offer(w)};
    if(had&&reg.waiting)ready(reg.waiting);
    reg.addEventListener('updatefound',()=>{const n=reg.installing;if(n)n.addEventListener('statechange',()=>{if(n.state==='installed'&&navigator.serviceWorker.controller)ready(reg.waiting||n)})});
  }).catch(()=>{});
  navigator.serviceWorker.addEventListener('controllerchange',()=>{if(had&&!reloading){reloading=true;location.reload()}});
}
