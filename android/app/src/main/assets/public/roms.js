// tap the phone picture: pop-up list of ROM builds from the Worker (with changelog + download count)
(function(){
const img=document.querySelector('img[src^="assets/img/a23.webp"]');if(!img||!SUGGEST_URL)return;
// every text goes through zt() (lang.js): the translations live in i18n/<code>.json under these English keys
const tr=k=>typeof zt==='function'?zt(k):k;
const rel=ms=>{try{const s=(ms-Date.now())/1000,u=[['year',31536e3],['month',2592e3],['day',86400],['hour',3600],['minute',60]];for(const[n,k]of u)if(Math.abs(s)>=k)return new Intl.RelativeTimeFormat(document.documentElement.lang||'en',{numeric:'auto'}).format(Math.round(s/k),n);return ''}catch(e){return ''}};
// downloads started on this site are counted as ref=site (the Worker's /dl/ link only)
const ref=u=>{try{const x=new URL(u);if(/^\/dl\//.test(x.pathname))x.searchParams.set('ref','site');return x.href}catch(e){return u}};
const el=(tag,text,cls)=>{const e=document.createElement(tag);if(text)e.textContent=text;if(cls)e.className=cls;return e};
const d=el('dialog','','roms');document.body.appendChild(d);
d.addEventListener('click',e=>{if(e.target===d)d.close()});
async function open(){
  const box=el('div'),list=el('div'),x=el('button',tr('Close'),'btn');
  x.type='button';x.onclick=()=>d.close();list.append(el('p',tr('Loading…')),el('div','','sk'),el('div','','sk'),el('div','','sk'));
  box.append(el('h3',tr('ROM versions')),list,x);d.replaceChildren(box);d.showModal();
  let shown='';
  const draw=roms=>{
    const newest=roms.reduce((a,v)=>!a||(v.date||0)>(a.date||0)?v:a,null);
    if(newest)try{localStorage.setItem('zlast',JSON.stringify({name:newest.name,info:newest.info||''}))}catch(e){}
    // device filter: remembered on this phone; releases that name no model are shown to everyone
    const models=v=>(`${v.name} ${v.info}`.toUpperCase().match(/\b(SM-)?(?!V)[A-Z]\d{3}[A-Z]?\b/g)||[]).map(c=>c.replace('SM-',''));
    const choices=[...new Set([(self.ZEST_CFG&&self.ZEST_CFG.DEVICE)||'',...roms.flatMap(models)].filter(Boolean))],sel=el('select','','field'),rows=[];
    let mine='';try{mine=localStorage.getItem('zdevice')||''}catch(e){}
    sel.setAttribute('aria-label',tr('Device'));
    [['','📱 '+tr('All devices')],...choices.map(c=>[c,'SM-'+c])].forEach(([v,n])=>{const o=el('option',n);o.value=v;sel.appendChild(o)});
    sel.value=choices.includes(mine)?mine:'';
    const filter=()=>rows.forEach(([row,m])=>row.hidden=!!sel.value&&m.length>0&&!m.includes(sel.value));
    sel.onchange=()=>{try{localStorage.setItem('zdevice',sel.value)}catch(e){}filter();document.dispatchEvent(new CustomEvent('zdevice'))};
    list.replaceChildren(sel,...roms.map(v=>{
      const item=el('div','','rom-item'),a=el('a','','rom');
      a.href=ref(v.url);a.target='_blank';a.rel='noopener';
      const info=el('span');
      // size is defined BEFORE meta reads it: a const read earlier throws a ReferenceError and the whole list failed to load
      const size=Number.isFinite(v.size)&&v.size>0?(v.size>=1e9?(v.size/1e9).toFixed(2)+' GB':Math.round(v.size/1e6)+' MB'):'';
      const meta=[v.info||'',size,v.date?new Date(v.date).toLocaleDateString(document.documentElement.lang||'en',{day:'numeric',month:'short',year:'numeric'}):'',Number.isFinite(v.dl)&&v.dl>0?'⬇ '+v.dl.toLocaleString(document.documentElement.lang||'en')+' '+tr('downloads'):''].filter(Boolean).join(' · ');
      const when=v.date?rel(v.date):'',nb=el('b',v.name||'ROM');
      if(v===newest&&v.date&&Date.now()-v.date<14*864e5)nb.appendChild(el('i',tr('New'),'nb'));
      info.append(nb,el('small',[meta,when].filter(Boolean).join(' · ')));
      a.append(info,el('em',tr('Download')));item.appendChild(a);
      const copier=(label,text,title)=>{const b=el('button',label,'clog rom-copy');b.type='button';if(title)b.title=title;b.onclick=async()=>{try{await navigator.clipboard.writeText(text);b.textContent=tr('Copied');setTimeout(()=>{b.textContent=label},1500)}catch(_){}};item.appendChild(b)};
      copier('🔗 '+tr('Copy link'),v.url);
      if(/^[a-f0-9]{64}$/i.test(v.sha256||''))copier('SHA256 '+v.sha256.slice(0,12)+'…',v.sha256,v.sha256);
      if(v.changelog){const dt=el('details','','clog');dt.append(el('summary',tr('What’s new')),el('pre',v.changelog));item.appendChild(dt)}
      rows.push([item,models(v)]);return item;
    }));
    filter();
    if(!roms.length)list.appendChild(el('p',tr('No versions yet.')));
    else{const all=el('a',tr('Full changelog'),'btn');all.href='changelog.html';list.appendChild(all)}
  };
  try{
    // the list from the last visit appears at once; the fresh one replaces it only when it differs
    try{const c=JSON.parse(localStorage.getItem('zroms')||'null');if(Array.isArray(c)&&c.length){draw(c);shown=JSON.stringify(c)}}catch(e){shown=''}
    const r=await fetch(new URL('roms',SUGGEST_URL),{cache:'no-cache'});if(!r.ok)throw 0;
    const roms=(await r.json()).filter(v=>v&&/^https:\/\//.test(v.url));
    const fresh=JSON.stringify(roms);
    if(fresh.length<2e5)try{localStorage.setItem('zroms',fresh)}catch(e){}
    if(fresh!==shown)draw(roms);
  }catch(e){if(shown)return;const again=el('button',tr('Try again'),'btn');again.type='button';again.onclick=open;list.replaceChildren(el('p',tr('Could not load the list.')),again)}
}
img.tabIndex=0;img.setAttribute('role','button');img.setAttribute('aria-haspopup','dialog');img.style.cursor='pointer';
img.addEventListener('click',open);
document.querySelector('.dlhint')?.addEventListener('click',open);
// keyboard: Enter and Space both open the list (a button must answer to both)
img.addEventListener('keydown',e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();open()}});
})();
