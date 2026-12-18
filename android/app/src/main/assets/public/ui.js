(function(){
const f=document.querySelector('footer .wrap');
if(f){
  const u=encodeURIComponent(location.href),t=encodeURIComponent(document.title),box=document.createElement('div');
  box.className='share';
  const mk=(href,label)=>{const a=document.createElement('a');a.target='_blank';a.rel='noopener';a.href=href;a.textContent=label;return a};
  box.append(mk('https://t.me/share/url?url='+u+'&text='+t,'Share on Telegram'),mk('https://wa.me/?text='+t+'%20'+u,'Share on WhatsApp'));
  f.appendChild(box);
}
const b=document.createElement('button');b.type='button';b.className='top';b.textContent='↑';b.hidden=true;b.setAttribute('aria-label','Back to top');
document.body.appendChild(b);
b.addEventListener('click',()=>scrollTo({top:0,behavior:'smooth'}));
if('IntersectionObserver' in window){
  const s=document.createElement('div');s.setAttribute('aria-hidden','true');
  s.style.cssText='position:absolute;top:500px;left:0;width:1px;height:1px;pointer-events:none';
  document.body.appendChild(s);
  new IntersectionObserver(es=>{const e=es[es.length-1];b.hidden=e.boundingClientRect.top>=0}).observe(s);
}else addEventListener('scroll',()=>{b.hidden=scrollY<500},{passive:true});
let c='purple';try{c=localStorage.getItem('zcolor')||'purple'}catch(e){}
function color(){document.documentElement.dataset.color=c;document.querySelectorAll('[data-accent]').forEach(x=>{const on=x.dataset.accent===c;x.classList.toggle('on',on);x.setAttribute('aria-pressed',on)})}
document.querySelectorAll('[data-accent]').forEach(x=>x.addEventListener('click',()=>{c=x.dataset.accent;try{localStorage.setItem('zcolor',c)}catch(e){}color()}));
color();
})();

// language chip in the nav: shows the active language, tap for the full list
(function(){
const wrap=document.querySelector('nav .wrap'),links=document.getElementById('links');
if(!wrap)return;
const L=[['ar','العربية'],['en','English'],['id','Indonesia'],['fa','فارسی'],['de','Deutsch'],['vi','Tiếng Việt'],['hi','हिन्दी'],['es','Español'],['pt','Português']];
const box=document.createElement('div');box.className='lsw-box';
box.innerHTML='<button type="button" class="lsw" aria-haspopup="true" aria-expanded="false" aria-label="Language"><svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c2.6 2.7 4 5.7 4 9s-1.4 6.3-4 9c-2.6-2.7-4-5.7-4-9s1.4-6.3 4-9z"/></svg><span class="lc" data-code="EN"></span></button><div class="lsw-list" hidden>'+L.map(x=>'<button type="button" data-lang="'+x[0]+'" lang="'+x[0]+'">'+x[1]+'</button>').join('')+'</div>';
links?links.after(box):wrap.appendChild(box);
const chip=box.querySelector('.lsw'),list=box.querySelector('.lsw-list'),lc=box.querySelector('.lc');
const show=c=>lc.dataset.code=c.toUpperCase();
let cur='en';try{cur=localStorage.getItem('zlang')||'en'}catch(e){}
show(cur);
const close=()=>{list.hidden=true;chip.setAttribute('aria-expanded','false')};
chip.addEventListener('click',e=>{e.stopPropagation();const o=list.hidden;list.hidden=!o;chip.setAttribute('aria-expanded',o)});
document.addEventListener('click',e=>{const b=e.target.closest('[data-lang]');if(b)show(b.dataset.lang);if(!box.contains(e.target)||b)close()});
document.addEventListener('keydown',e=>{if(e.key==='Escape'&&!list.hidden){close();chip.focus()}});
})();

// on/off preferences, applied on every page
// Lite mode (data-pref="lite") forces animations, blur and page transitions off without touching the saved choices.
(function(){
const root=document.documentElement,Z=window.zLite||{on:()=>false,set:()=>false,apply:()=>false,auto:()=>false};
const def={amoled:'off',blur:'on',anim:'on',trans:'on'},draws=[];
Object.keys(def).forEach(k=>{
  let v=def[k];try{v=localStorage.getItem('z'+k)||v}catch(e){}
  const btn=document.querySelector('[data-pref="'+k+'"]');
  const draw=()=>{
    const lock=k!=='amoled'&&Z.on();
    root.setAttribute('data-'+k,lock?'off':v);
    if(btn){btn.setAttribute('aria-checked',!lock&&v==='on');btn.classList.toggle('lite-lock',lock)}
  };
  if(btn)btn.addEventListener('click',()=>{v=v==='on'?'off':'on';try{localStorage.setItem('z'+k,v)}catch(e){}draw()});
  draws.push(draw);draw();
});
const lb=document.querySelector('[data-pref="lite"]');
const drawLite=()=>{root.setAttribute('data-lite',Z.on()?'on':'off');if(lb)lb.setAttribute('aria-checked',Z.on());draws.forEach(f=>f())};
if(lb)lb.addEventListener('click',()=>{Z.set(!Z.on());drawLite()});
drawLite();
// first visit on a weak device: say that Lite was switched on for them (once)
if(Z.auto()){
  let told=false;try{told=localStorage.getItem('zlite_note')==='1'}catch(e){}
  if(!told){
    try{localStorage.setItem('zlite_note','1')}catch(e){}
    setTimeout(()=>{
      let l='en';try{l=localStorage.getItem('zlang')||'en'}catch(e){}
      const t=document.createElement('div');t.className='zgold-msg zlite-msg';t.setAttribute('role','status');
      t.textContent=l==='ar'?'⚡ فعّلنا وضع Lite تلقائيًا لجهازك. تقدر تغيّره من الإعدادات':'⚡ Lite mode was turned on for your device. You can change it in Settings';
      document.body.appendChild(t);setTimeout(()=>t.remove(),5000);
    },900);
  }
}
})();

// full screen: browsers leave it on every page change, so re-enter on the first tap
(function(){
const el=document.documentElement;
if(!el.requestFullscreen||!document.fullscreenEnabled)return;
const btn=document.getElementById('fsbtn');
let on=false;try{on=localStorage.getItem('zfull')==='on'}catch(e){}
const draw=()=>{if(btn)btn.setAttribute('aria-checked',on)};
const enter=()=>{if(!document.fullscreenElement)el.requestFullscreen({navigationUI:'hide'}).catch(()=>{})};
let armed=true;
document.addEventListener('click',e=>{
  if(!armed||!on||e.target.closest('a,#fsbtn'))return;
  armed=false;enter();
},true);
if(btn){
  btn.hidden=false;
  btn.addEventListener('click',()=>{
    on=!on;armed=false;try{localStorage.setItem('zfull',on?'on':'off')}catch(e){}
    if(on)enter();else if(document.fullscreenElement)document.exitFullscreen().catch(()=>{});
    draw();
  });
}
draw();
})();

// secret gold color: tap the crown 7 times
(function(){
let open=false;try{open=localStorage.getItem('zgold')==='1'}catch(e){}
const dot=document.querySelector('[data-accent="gold"]');
if(dot)dot.hidden=!open;
const crown=document.querySelector('.zp-crown');
if(!crown)return;
let n=0,timer;
crown.addEventListener('click',()=>{
  clearTimeout(timer);timer=setTimeout(()=>{n=0},2000);
  if(++n<7)return;
  n=0;
  try{localStorage.setItem('zgold','1');localStorage.setItem('zcolor','gold')}catch(e){}
  document.documentElement.dataset.color='gold';
  const t=document.createElement('div');t.className='zgold-msg';t.setAttribute('role','status');
  t.textContent=document.documentElement.lang==='ar'?'👑 فتحت اللون الذهبي السري':'👑 Secret gold color unlocked';
  document.body.appendChild(t);setTimeout(()=>t.remove(),3000);
});
})();

// smooth scroll for in-page anchors only (not for Ctrl+F, back/forward or every programmatic jump)
document.addEventListener('click',e=>{
  const a=e.target.closest('a[href^="#"]');
  if(!a||a.classList.contains('skip')||e.defaultPrevented||e.button||e.ctrlKey||e.metaKey||e.shiftKey||a.hash.length<2)return;
  if(document.documentElement.dataset.anim==='off'||matchMedia('(prefers-reduced-motion: reduce)').matches||(window.zLite&&zLite.on()))return;
  let t=null;try{t=document.getElementById(decodeURIComponent(a.hash.slice(1)))}catch(err){return}
  if(!t)return;
  e.preventDefault();t.scrollIntoView({behavior:'smooth'});history.pushState(null,'',a.hash);
});

// soft transition between pages
(function(){
const el=document.documentElement;
const vt='CSSViewTransitionRule' in window; // native cross-document transitions (see style.css)
const ok=()=>!vt&&el.dataset.trans!=='off'&&el.dataset.anim!=='off'&&!matchMedia('(prefers-reduced-motion: reduce)').matches;
if(ok())el.classList.add('zin');
addEventListener('pageshow',e=>{if(e.persisted)el.classList.remove('zout','zin')});
document.addEventListener('click',e=>{
  const a=e.target.closest('a[href]');
  if(!a||!ok()||e.defaultPrevented||e.button||e.ctrlKey||e.metaKey||e.shiftKey||a.target||a.hasAttribute('download'))return;
  const to=new URL(a.href,location.href);
  if(to.origin!==location.origin||!/(\.html|\/)$/.test(to.pathname)||to.pathname===location.pathname)return;
  e.preventDefault();el.classList.remove('zin');el.classList.add('zout');
  setTimeout(()=>{location.href=to.href},90);
});
})();

// splash: once per launch, only when opened as an app (add ?splash to preview)
(function(){
const app=matchMedia('(display-mode: standalone),(display-mode: fullscreen)').matches&&!document.fullscreenElement;
const preview=new URLSearchParams(location.search).has('splash');
let seen=false;try{seen=sessionStorage.getItem('zsplash')==='1';if(app)sessionStorage.setItem('zsplash','1')}catch(e){}
if(window.zLite&&zLite.on())return;
if(!preview&&(!app||seen))return;
const s=document.createElement('div');s.className='zsplash';s.setAttribute('aria-hidden','true');s.innerHTML='<b>Z</b>';
document.body.appendChild(s);
setTimeout(()=>{s.classList.add('bye');setTimeout(()=>s.remove(),350)},900);
})();

// Lite: images below the fold load lazily and decode off the main thread
(function(){
if(!(window.zLite&&zLite.on()))return;
document.querySelectorAll('img').forEach(i=>{if(!i.hasAttribute('loading'))i.loading='lazy';i.decoding='async'});
})();

// v120: copy buttons for code blocks, "install the app" hint, native share button
(function(){
const ar=document.documentElement.lang==='ar',S=(a,b)=>ar?a:b;
// copy button on every <pre> (the site has none today; this keeps future command blocks easy to copy)
document.querySelectorAll('main pre').forEach(p=>{
  if(p.querySelector('.cp'))return;p.classList.add('hascp');
  const b=document.createElement('button');b.type='button';b.className='cp';b.textContent=S('نسخ','Copy');
  b.addEventListener('click',async()=>{try{await navigator.clipboard.writeText(p.innerText.replace(b.textContent,'').trim());b.textContent=S('تم','Copied');setTimeout(()=>b.textContent=S('نسخ','Copy'),1500)}catch(_){}});
  p.appendChild(b);
});
// native share sheet where the browser has one (phones)
const box=document.querySelector('footer .share');
if(box&&navigator.share){
  const b=document.createElement('a');b.href='#';b.setAttribute('role','button');b.textContent=S('مشاركة','Share');
  b.addEventListener('click',e=>{e.preventDefault();navigator.share({title:document.title,url:location.href}).catch(()=>{})});
  box.prepend(b);
}
// PWA install hint: only on the second visit or later, never when already installed, once dismissed it stays away
let ev=null;const get=k=>{try{return localStorage.getItem(k)}catch(_){return null}},set=(k,v)=>{try{localStorage.setItem(k,v)}catch(_){}};
const visits=(+get('zvisits')||0)+1;set('zvisits',String(visits));
addEventListener('beforeinstallprompt',e=>{
  e.preventDefault();ev=e;
  if(visits<2||get('zinst')==='1'||matchMedia('(display-mode: standalone)').matches)return;
  const d=document.createElement('div');d.className='ztoast';d.setAttribute('role','status');
  const t=document.createElement('span');t.textContent=S('ثبّت Project Zest على موبايلك.','Install Project Zest on your phone.');
  const y=document.createElement('button');y.type='button';y.className='btn';y.textContent=S('تثبيت','Install');
  y.onclick=async()=>{d.remove();try{await ev.prompt()}catch(_){}set('zinst','1')};
  const x=document.createElement('button');x.type='button';x.className='x';x.setAttribute('aria-label',S('إغلاق','Close'));x.textContent='\u00d7';
  x.onclick=()=>{d.remove();set('zinst','1')};
  d.append(t,y,x);document.body.appendChild(d);
});
addEventListener('appinstalled',()=>set('zinst','1'));
})();
