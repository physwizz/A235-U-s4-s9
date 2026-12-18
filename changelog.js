// changelog.html: every build from the Worker's /roms, newest first. Each card has an id (#r-<id>) so one build can be linked.
(function(){
const box=document.getElementById('rels');if(!box||typeof SUGGEST_URL==='undefined'||!SUGGEST_URL)return;
const tr=k=>typeof zt==='function'?zt(k):k;
// downloads started on this site are counted as ref=site (the Worker's /dl/ link only)
const ref=u=>{try{const x=new URL(u);if(/^\/dl\//.test(x.pathname))x.searchParams.set('ref','site');return x.href}catch(e){return u}};
const el=(tag,text,cls)=>{const e=document.createElement(tag);if(text)e.textContent=text;if(cls)e.className=cls;return e};
const lang=()=>document.documentElement.lang||'en';
// same rule as roms.js and the Worker: SM-A235F / A235F name a model; a leading V (v130) is a version
const models=v=>(`${v.name} ${v.info}`.toUpperCase().match(/\b(SM-)?(?!V)[A-Z]\d{3}[A-Z]?\b/g)||[]).map(c=>c.replace('SM-',''));
let roms=null;
function copier(label,text){
  const b=el('button',label,'btn');b.type='button';
  b.onclick=async()=>{try{await navigator.clipboard.writeText(text);b.textContent=tr('Copied');setTimeout(()=>{b.textContent=label},1500)}catch(_){}};
  return b;
}
// release notes: "- item" lines become a list, a short line ending in ":" becomes a heading, the rest is a paragraph (all as text)
function notes(text){
  const box=el('div','','notes');let ul=null;
  for(const raw of String(text).split('\n')){
    const line=raw.trim();if(!line){ul=null;continue}
    const m=/^[-•*]\s+(.+)$/.exec(line);
    if(m){if(!ul){ul=el('ul');box.appendChild(ul)}ul.appendChild(el('li',m[1]));continue}
    ul=null;
    box.appendChild(/^[^:]{1,40}:$/.test(line)?el('h3',line.slice(0,-1)):el('p',line));
  }
  return box;
}
// "Report a problem with this build": opens Telegram and copies a message that already names the build and the phone model
function report(v){
  const a=el('a',tr('Report a problem with this build'),'btn sm rep');a.href='https://t.me/solstice081';a.target='_blank';a.rel='noopener';
  a.addEventListener('click',()=>{
    let m='';try{m=localStorage.getItem('zdevice')||''}catch(e){}
    const msg='Problem with '+(v.name||'ROM')+'\nPhone model: '+(m?'SM-'+m:'')+'\nWhat I did:\nWhat went wrong:';
    try{navigator.clipboard.writeText(msg).catch(()=>{})}catch(e){}
  });
  return a;
}
function card(v,newest){
  const id='r-'+String(v.id||'').replace(/[^\w-]/g,''),a=el('article','','card rel');a.id=id;
  const h=el('h2'),link=el('a',v.name||'ROM');link.href='#'+id;h.appendChild(link);
  if(v===newest&&v.date&&Date.now()-v.date<14*864e5)h.appendChild(el('i',tr('New'),'nb'));
  if(/\b(alpha|beta|rc\d*|test(ing)?|canary)\b/i.test(v.name||''))h.appendChild(el('i','Beta','nb')); // same rule as the Worker's /ota channel
  const size=Number.isFinite(v.size)&&v.size>0?(v.size>=1e9?(v.size/1e9).toFixed(2)+' GB':Math.round(v.size/1e6)+' MB'):'';
  const meta=[v.info||'',size,v.date?new Date(v.date).toLocaleDateString(lang(),{day:'numeric',month:'short',year:'numeric'}):'',Number.isFinite(v.dl)&&v.dl>0?'⬇ '+v.dl.toLocaleString(lang())+' '+tr('downloads'):''].filter(Boolean).join(' · ');
  a.append(h,el('p',meta,'meta muted'));
  const row=el('p','','btnrow'),dl=el('a',tr('Download'),'btn p');dl.href=ref(v.url);dl.target='_blank';dl.rel='noopener';
  row.append(dl,copier('🔗 '+tr('Copy link'),location.origin+location.pathname+'#'+id));a.appendChild(row);
  if(/^[a-f0-9]{64}$/i.test(v.sha256||'')){
    const s=el('div','','sha'),f=/^[\w.()-]{1,200}$/.test(v.file||'')?v.file:'file.zip'; // the real file name: ready-to-paste check commands
    s.append(copier('SHA256',v.sha256),el('code',v.sha256),copier('Windows','certutil -hashfile "'+f+'" SHA256'),copier('Linux / Mac','sha256sum "'+f+'"'));a.appendChild(s)
  }
  if(v.changelog)a.appendChild(notes(v.changelog));
  a.appendChild(report(v));
  return a;
}
function draw(){
  if(!roms)return;
  const newest=roms.reduce((a,v)=>!a||(v.date||0)>(a.date||0)?v:a,null);
  const choices=[...new Set(roms.flatMap(models))],sel=el('select','','field'),rows=[];
  let mine='';try{mine=localStorage.getItem('zdevice')||''}catch(e){}
  sel.setAttribute('aria-label',tr('Device'));
  [['','📱 '+tr('All devices')],...choices.map(c=>[c,'SM-'+c])].forEach(([v,n])=>{const o=el('option',n);o.value=v;sel.appendChild(o)});
  sel.value=choices.includes(mine)?mine:'';
  const filter=()=>rows.forEach(([c,m])=>c.hidden=!!sel.value&&m.length>0&&!m.includes(sel.value));
  sel.onchange=()=>{try{localStorage.setItem('zdevice',sel.value)}catch(e){}filter();document.dispatchEvent(new CustomEvent('zdevice'))};
  const cards=roms.map(v=>{const c=card(v,newest);rows.push([c,models(v)]);return c});
  box.replaceChildren(...(choices.length>1?[sel]:[]),...cards);
  if(!roms.length)box.replaceChildren(el('p',tr('No versions yet.'),'muted'));
  filter();
  // a shared link (#r-<id>) jumps to its build once the list is on the page
  const t=location.hash&&document.getElementById(decodeURIComponent(location.hash.slice(1)));
  if(t){t.hidden=false;t.scrollIntoView()}
}
async function load(){
  try{
    const r=await fetch(new URL('roms',SUGGEST_URL),{cache:'no-cache'});if(!r.ok)throw 0;
    roms=(await r.json()).filter(v=>v&&/^https:\/\//.test(v.url));draw();
  }catch(e){
    const again=el('button',tr('Try again'),'btn');again.type='button';again.onclick=()=>{box.replaceChildren(el('p',tr('Loading…'),'muted'));load()};
    box.replaceChildren(el('p',tr('Could not load the list.'),'muted'),again);
  }
}
// back to top: only after the page has been scrolled a while
const up=document.getElementById('totop');
if(up){
  const label=()=>up.setAttribute('aria-label',tr('Back to top'));label();
  up.onclick=()=>scrollTo({top:0,behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'auto':'smooth'});
  addEventListener('scroll',()=>{up.hidden=scrollY<700},{passive:true});
  document.addEventListener('zlang',label);
}
document.addEventListener('zlang',draw); // lang.js: the dictionary is ready or the language changed
load();
})();
