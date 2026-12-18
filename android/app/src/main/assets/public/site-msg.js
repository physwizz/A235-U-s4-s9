// announcement / maintenance bar controlled from the admin page
fetch(self.ZEST_CFG.API+'site',{cache:'no-store'}).then(r=>r.json()).then(c=>{
  const t=[c.maint&&'🛠️ الموقع تحت الصيانة حاليًا',c.banner].filter(Boolean).join(' • '),main=document.querySelector('main');
  if(!t||!main)return;
  const d=document.createElement('div');d.className='note';d.dir='auto';d.textContent=t;main.prepend(d);
}).catch(()=>{});
