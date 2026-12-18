// v87: ROM colour theme, side-scrolling screenshot gallery, scroll reveal
(function(){
const root=document.documentElement;
const lowPower=()=>!!(window.zLite&&window.zLite.on())||root.dataset.lite==='on';
window.__zLowPower=lowPower;
root.classList.toggle('z-low-power',lowPower());
const noMotion=()=>lowPower()||(window.ZestPerf&&window.ZestPerf.isLite())||root.dataset.anim==='off'||matchMedia('(prefers-reduced-motion: reduce)').matches;
const lang=()=>root.lang||'en';

/* ---------- 1. site colour follows the ROM wallpaper ---------- */
const BASE=224;            // hue the stylesheet uses before --hs is added
let hs=0;                  // current --hs (kept unbounded so the fade takes the short way round)
function hueOf(img){
  try{
    const w=24,c=document.createElement('canvas');c.width=c.height=w;
    const x=c.getContext('2d',{willReadFrequently:true});x.drawImage(img,0,0,w,w);
    const d=x.getImageData(0,0,w,w).data;let sx=0,sy=0,tw=0;
    for(let i=0;i<d.length;i+=4){
      const r=d[i]/255,g=d[i+1]/255,b=d[i+2]/255,mx=Math.max(r,g,b),mn=Math.min(r,g,b),l=(mx+mn)/2,dl=mx-mn;
      if(dl<.08)continue;
      const k=1-Math.abs(2*l-1),s=dl/(k||1);
      let h=mx===r?((g-b)/dl)%6:mx===g?(b-r)/dl+2:(r-g)/dl+4;h*=60;if(h<0)h+=360;
      const wt=s*k;sx+=Math.cos(h*Math.PI/180)*wt;sy+=Math.sin(h*Math.PI/180)*wt;tw+=wt;
    }
    return tw<2?null:(Math.atan2(sy,sx)*180/Math.PI+360)%360;
  }catch(e){return null}
}
function setHue(H){
  if(H==null)return;
  const d=(((H-BASE)-hs)%360+540)%360-180;
  hs+=d;root.style.setProperty('--hs',hs.toFixed(1));
  try{localStorage.setItem('zhue',String(Math.round(H)))}catch(e){}
}
let wall=null;             // hue of the ROM wallpaper (home/lock screen)
function loadWall(cb){
  if(wall!=null)return cb(wall);
  const im=new Image();
  im.onload=()=>{wall=hueOf(im);cb(wall)};
  im.src='assets/img/thumb-lockscreen.webp';
}
function syncTheme(){
  const on=root.dataset.color==='rom';
  root.classList.toggle('zrom',on);
  if(!on){root.style.removeProperty('--hs');hs=0;return}
  let cached=null;try{cached=localStorage.getItem('zhue')}catch(e){}
  if(cached!=null&&cached!=='')setHue(+cached);
  if(!window.__zShotHue)loadWall(setHue);else window.__zShotHue();
}
new MutationObserver(syncTheme).observe(root,{attributes:true,attributeFilter:['data-color']});

/* ---------- 2. screenshots: swipe sideways, colour follows the picture ---------- */
const shots=document.getElementById('shots');
if(shots){
  const items=[...shots.querySelectorAll('.shot')];
  shots.classList.add('gal');shots.tabIndex=0;
  shots.setAttribute('role','region');
  const L={ar:['السابق','التالي','لقطات الشاشة'],en:['Previous','Next','Screenshots']};
  const t=()=>L[lang()]||L.en;
  shots.setAttribute('aria-label',t()[2]);
  const nav=document.createElement('div');nav.className='shots-nav';
  nav.innerHTML='<button type="button" class="prev"></button><span aria-live="polite"></span><button type="button" class="next"></button>';
  shots.after(nav);
  const sw=document.createElement('div');sw.className='shots-wrap';shots.before(sw);sw.append(shots);
  const [prev,next]=nav.querySelectorAll('button'),count=nav.querySelector('span');
  const labels=()=>{prev.setAttribute('aria-label',t()[0]);next.setAttribute('aria-label',t()[1])};
  labels();new MutationObserver(labels).observe(root,{attributes:true,attributeFilter:['lang']});

  const centred=()=>{
    const r=shots.getBoundingClientRect(),mid=r.left+r.width/2;let best=0,bd=1e9;
    items.forEach((it,i)=>{const b=it.getBoundingClientRect(),d=Math.abs(b.left+b.width/2-mid);if(d<bd){bd=d;best=i}});
    return best;
  };
  const hueFor=i=>{
    const it=items[i],img=it.querySelector('img');
    if(it.dataset.hue===undefined&&img&&img.complete&&img.naturalWidth){const h=hueOf(img);it.dataset.hue=h==null?'':h}
    return it.dataset.hue===''||it.dataset.hue===undefined?null:+it.dataset.hue;
  };
  let cur=-1,queued=false;
  let hueT=0;
  const draw=now=>{
    queued=false;now=now===true;const i=centred();
    items.forEach((it,k)=>it.classList.toggle('cur',k===i));
    count.textContent=(i+1)+' / '+items.length;
    if(i!==cur){cur=i;clearTimeout(hueT);if(root.dataset.color==='rom'){if(now)setHue(hueFor(i));else hueT=setTimeout(()=>{if(root.dataset.color==='rom')setHue(hueFor(cur))},160)}}
  };
  window.__zShotHue=()=>{cur=-1;draw(true)};
  const queue=()=>{if(!queued){queued=true;requestAnimationFrame(draw)}};
  shots.addEventListener('scroll',queue,{passive:true});
  addEventListener('resize',queue);
  items.forEach(it=>it.querySelector('img')?.addEventListener('load',()=>{cur=-1;queue()}));
  const go=dir=>{
    const rtl=getComputedStyle(shots).direction==='rtl',w=items[0].offsetWidth+16;
    shots.scrollBy({left:(rtl?-dir:dir)*w,behavior:noMotion()?'auto':'smooth'});
  };
  prev.addEventListener('click',()=>go(-1));next.addEventListener('click',()=>go(1));
  draw();
}

/* ---------- 3. cards fade in as they scroll into view ---------- */
if('IntersectionObserver' in window&&!noMotion()){
  const SEL='.card:not(.zrv-skip),.feat,.tile,.zp-card,.rom-story-card,.term,.cmp,.app';
  const io=new IntersectionObserver(es=>{
    const fresh=es.filter(e=>e.isIntersecting);
    fresh.forEach((e,i)=>{
      const el=e.target;io.unobserve(el);
      el.style.setProperty('--zd',Math.min(i,5)*70+'ms');
      requestAnimationFrame(()=>el.classList.add('zrv-in'));
      setTimeout(()=>{el.classList.remove('zrv','zrv-in');el.style.removeProperty('--zd')},900+i*70);
    });
  },{threshold:.12,rootMargin:'0px 0px -6% 0px'});
  document.querySelectorAll(SEL).forEach(el=>{
    if(el.closest('#shots,dialog'))return;
    if(el.getBoundingClientRect().top<innerHeight*.95)return; // already on screen: leave it alone
    el.classList.add('zrv');io.observe(el);
  });
}
syncTheme();
})();


// Deferred cosmetic enhancements: icons and pointer feedback.
// line icons: swaps each icon emoji for an SVG (an unknown emoji stays as it is)
(function(){
const P={"🏠":"M3 11l9-8 9 8M5 10v10h5v-6h4v6h5V10","👤":"M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M4 21a8 7 0 0 1 16 0","✨":"M11 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2zM19 16v5M16.500 18.500h5","⚡":"M13 2L4 14h7l-1 8 9-12h-7z","🎛":"M4 7h9M17 7h3M4 17h3M11 17h9M13 7a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M7 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0","🖼":"M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2zM3 17l5-5 5 5 3-3 5 5M14.0 9a1.5 1.5 0 1 0 3.0 0a1.5 1.5 0 1 0 -3.0 0","📱":"M10 2h4a3 3 0 0 1 3 3v14a3 3 0 0 1 -3 3h-4a3 3 0 0 1 -3 -3v-14a3 3 0 0 1 3 -3zM11 18h2","⚙":"M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M5 12a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2","📘":"M5 4a2 2 0 0 1 2-2h12v17H7a2 2 0 0 0 0 4h12M5 4v17","⬇":"M12 3v12M7 10l5 5 5-5M5 21h14","🎞":"M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2zM8 4v16M16 4v16M3 12h18","💾":"M5 3h11l5 5v13H3V5a2 2 0 0 1 2-2zM7 3v5h8M7 21v-7h10v7","🫧":"M3 14a6 6 0 1 0 12 0a6 6 0 1 0 -12 0M14 6a3 3 0 1 0 6 0a3 3 0 1 0 -6 0","🕘":"M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M12 7v5H8","☀":"M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2","🧽":"M4 15l9-10 7 7-8 8H9zM9 10l7 7M12 20h9","✂":"M3 6a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M3 18a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M8.500 8l11.500 10M8.500 16L20 6","👥":"M5.5 8a3.5 3.5 0 1 0 7.0 0a3.5 3.5 0 1 0 -7.0 0M2 20a7 6 0 0 1 14 0M16 5a3.500 3.500 0 0 1 0 7M18 14a6 6 0 0 1 4 6","🧹":"M19 3l-7 8M9 10l6 5-3 6-9-5zM7 15l-1 3","💬":"M4 4h16v12H9l-5 4z","🔤":"M3 18L8 6l5 12M5 14h6M21 11v7M21 14a3 3 0 1 0 0 1","🔢":"M9 3L7 21M17 3l-2 18M4 9h17M3 15h17","🎧":"M4 15v-3a8 8 0 0 1 16 0v3M4 14h2a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1zM18 14h2a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1z","🛠":"M14 7a4 4 0 0 0 5 5l-9 9-4-4 9-9M14 7a4 4 0 0 1 5-4l-3 3 2 3 3-2","📞":"M5 3h4l2 5-3 2a12 12 0 0 0 6 6l2-3 5 2v4a2 2 0 0 1-2 2A17 17 0 0 1 3 5a2 2 0 0 1 2-2z","🌋":"M3 21l6-11h6l6 11zM12 6V2M8 6L6 3M16 6l2-3","🔑":"M4 15a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M11 12l9-9M16 7l3 3","✅":"M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M8 12l3 3 5-6","🙈":"M3 3l18 18M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12","💻":"M6 4h12a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2zM2 20h20","⏬":"M6 5l6 6 6-6M6 13l6 6 6-6","📦":"M3 7l9-4 9 4v10l-9 4-9-4zM3 7l9 4 9-4M12 11v10","🔒":"M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2zM8 11V7a4 4 0 0 1 8 0v4","📷":"M3 8h4l2-3h6l2 3h4v12H3zM8.5 13a3.5 3.5 0 1 0 7.0 0a3.5 3.5 0 1 0 -7.0 0","☁":"M7 19a5 5 0 0 1-1-10 7 7 0 0 1 13 2 4 4 0 0 1-1 8z","🎮":"M7 7h10a5 5 0 0 1 5 5v1a5 5 0 0 1 -5 5h-10a5 5 0 0 1 -5 -5v-1a5 5 0 0 1 5 -5zM7 10v5M4.500 12.500h5M16 11h.01M18 14h.01","🗑":"M4 7h16M9 7V4h6v3M6 7l1 14h10l1-14","🏝":"M7 8h10a4 4 0 0 1 4 4v0a4 4 0 0 1 -4 4h-10a4 4 0 0 1 -4 -4v0a4 4 0 0 1 4 -4zM7 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0","🎚":"M6 3v18M12 3v18M18 3v18M4 15h4M10 8h4M16 13h4","📶":"M4 20v-3M9 20v-7M14 20V9M19 20V4","🧼":"M8 10h8a4 4 0 0 1 4 4v2a4 4 0 0 1 -4 4h-8a4 4 0 0 1 -4 -4v-2a4 4 0 0 1 4 -4zM6 5a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M13.5 6a1.5 1.5 0 1 0 3.0 0a1.5 1.5 0 1 0 -3.0 0","🆔":"M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2zM6 11a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M5 16a3 3 0 0 1 6 0M14 10h4M14 14h4","🌙":"M20 14A8 8 0 0 1 10 4a8 8 0 1 0 10 10z","⬛":"M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M12 3v18M12 7h6M12 12h9M12 17h6","🌫":"M12 3s7 7 7 11a7 7 0 0 1-14 0c0-4 7-11 7-11z","🔀":"M3 7h4l10 10h4M3 17h4L17 7h4M18 4l3 3-3 3M18 14l3 3-3 3","📺":"M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5","🌐":"M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M3 12h18M12 3c6 6 6 12 0 18-6-6-6-12 0-18","🌞":"M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2","🧑":"M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M4 21a8 7 0 0 1 16 0"};
document.querySelectorAll('.links a:not(:last-child) i,.ico,.zset i').forEach(el=>{
  const d=P[el.textContent.replace(/\uFE0F/g,'').trim()];
  if(!d)return;
  const k=el.textContent.replace(/\uFE0F/g,'').trim();
  el.innerHTML='<svg class="li li-'+(k==='\u2699'?'spin':k==='\u2728'?'flash':'pop')+'" viewBox="0 0 24 24" aria-hidden="true"><path d="'+d+'"/></svg>';
});
document.addEventListener('touchstart',()=>{},{passive:true}); // lets :active work on iOS
})();

// touch effects: attach only while the runtime policy allows decorative work.
(function(){
let lit=null,pmq=false,pme=null,active=false,shineObserver=null;
const root=document.documentElement;
const low=()=>typeof window.__zLowPower==='function'?window.__zLowPower():root.dataset.lite==='on';
const canRun=()=>!low()&&!(window.ZestPerf&&window.ZestPerf.isLite())&&!document.hidden&&!matchMedia('(prefers-reduced-motion: reduce)').matches;
const clearGlow=()=>{pme=null;if(lit){lit.classList.remove('glow');lit=null}};
const move=(card,e)=>{const r=card.getBoundingClientRect();card.style.setProperty('--x',e.clientX-r.left+'px');card.style.setProperty('--y',e.clientY-r.top+'px');card.classList.add('glow')};
const onDown=e=>{
  if(!canRun())return;
  const card=e.target.closest('.card');if(card){lit=card;move(card,e)}
  const icon=e.target.closest('a,button,.card')?.querySelector('.li');
  if(icon){icon.classList.remove('go');icon.getBoundingClientRect();icon.classList.add('go')}
};
const onMove=e=>{
  if(!canRun())return;pme=e;if(pmq)return;pmq=true;
  requestAnimationFrame(()=>{pmq=false;const ev=pme;if(!ev||!canRun())return;const card=ev.target.closest('.card');if(card){if(lit&&lit!==card)lit.classList.remove('glow');lit=card;move(card,ev)}});
};
const onUp=()=>clearGlow();
const wide=()=>document.querySelectorAll('#features .grid>.card:nth-child(5n+1),#explore .grid>.card:first-child,#explore .grid>.card:last-child');
const stop=()=>{
  if(!active)return;active=false;
  document.removeEventListener('pointerdown',onDown);document.removeEventListener('pointermove',onMove);
  document.removeEventListener('pointerup',onUp);document.removeEventListener('pointercancel',onUp);
  clearGlow();if(shineObserver){shineObserver.disconnect();shineObserver=null}
};
const start=()=>{
  if(active||!canRun())return;active=true;
  document.addEventListener('pointerdown',onDown);document.addEventListener('pointermove',onMove,{passive:true});
  document.addEventListener('pointerup',onUp);document.addEventListener('pointercancel',onUp);
  if('IntersectionObserver'in window){
    shineObserver=new IntersectionObserver(entries=>entries.forEach(entry=>{
      if(!entry.isIntersecting||!canRun())return;
      const card=entry.target;card.classList.add('shine');shineObserver.unobserve(card);
      setTimeout(()=>card.classList.remove('shine'),1700);
    }),{threshold:.6});
    wide().forEach(card=>shineObserver.observe(card));
  }
};
const sync=()=>canRun()?start():stop();
addEventListener('zperfmode',sync);addEventListener('visibilitychange',sync);addEventListener('pageshow',sync);
addEventListener('zlitechange',sync);sync();
})();
