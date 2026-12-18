// announcement / maintenance bar + site background controlled from the admin page
(function(){
  // background image chosen in the admin panel (remembered so it shows instantly on the next page)
  const de=document.documentElement;
  const setBg=u=>{
    if(typeof u==='string'&&/^https:\/\//i.test(u)){de.style.setProperty('--zest-bg-img','url("'+u.replace(/["\\\n\r]/g,'')+'")');de.setAttribute('data-custom-bg','')}
    else{de.style.removeProperty('--zest-bg-img');de.removeAttribute('data-custom-bg')}
  };
  try{const c=localStorage.getItem('zbg');if(c)setBg(c)}catch(e){}
  window.ZestSiteBg={set:setBg};
})();
fetch(self.ZEST_CFG.API+'site',{cache:'no-store'}).then(r=>r.json()).then(c=>{
  try{window.ZestSiteBg.set(c.bg||'');if(c.bg)localStorage.setItem('zbg',c.bg);else localStorage.removeItem('zbg')}catch(e){}
  const t=[c.maint&&'🛠️ الموقع تحت الصيانة حاليًا',c.banner].filter(Boolean).join(' • '),main=document.querySelector('main');
  if(!t||!main)return;
  const d=document.createElement('div');d.className='note';d.dir='auto';d.textContent=t;main.prepend(d);
}).catch(()=>{});
