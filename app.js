// v94: Lite mode (window.zLite) - runs first so every later script sees the final state.
// Stored choice wins; with no choice it turns on by itself for weak phones / data saver / slow connections (2G, 3G, under 1.5 Mbps).
window.zLite=(function(){
  const root=document.documentElement,n=navigator,c=n.connection||{};
  const get=()=>{try{return localStorage.getItem('zlite')}catch(e){return null}};
  const weak=()=>{
    const m=n.deviceMemory,k=n.hardwareConcurrency;
    return c.saveData===true||(matchMedia&&matchMedia('(prefers-reduced-motion: reduce)').matches)||/(^|-)2g$/.test(c.effectiveType||'')||c.effectiveType==='3g'||(c.downlink>0&&c.downlink<1.5)||(m&&m<=1)||(k&&k<=2)||(m&&m<=2&&k&&k<=4)||false;
  };
  const on=()=>{const v=get();return v?v==='on':weak()};
  const apply=()=>{
    const o=on();root.setAttribute('data-lite',o?'on':'off');if(root.classList)root.classList.toggle('z-low-power',o);
    if(o)['anim','blur','trans'].forEach(k=>root.setAttribute('data-'+k,'off'));
    return o;
  };
  const set=v=>{try{localStorage.setItem('zlite',v?'on':'off')}catch(e){}return apply()};
  apply();
  return{on,set,apply,auto:()=>get()===null&&weak()};
})();

(function(){
  // Privacy-friendly Web Vitals / runtime diagnostics: in-memory only, no network beacon.
  const perf={lcp:0,cls:0,maxEvent:0,longTasks:0,longTaskMs:0};
  const observe=(type,fn)=>{try{if(PerformanceObserver.supportedEntryTypes.includes(type)){const o=new PerformanceObserver(list=>fn(list.getEntries()));o.observe({type,buffered:true})}}catch(_){}};
  observe('largest-contentful-paint',es=>{for(const e of es)perf.lcp=Math.round(e.startTime)});
  observe('layout-shift',es=>{for(const e of es)if(!e.hadRecentInput)perf.cls=+(perf.cls+e.value).toFixed(4)});
  observe('event',es=>{for(const e of es)if(e.interactionId)perf.maxEvent=Math.max(perf.maxEvent,Math.round(e.duration))});
  observe('longtask',es=>{for(const e of es){perf.longTasks++;perf.longTaskMs=Math.round(perf.longTaskMs+e.duration)}});
  window.zPerf={snapshot:()=>({...perf,domReady:Math.round(performance.now())}),reset:()=>{perf.lcp=perf.cls=perf.maxEvent=perf.longTasks=perf.longTaskMs=0}};
  if(new URLSearchParams(location.search).has('perf'))addEventListener('pagehide',()=>console.info('[Project Zest performance]',window.zPerf.snapshot()),{once:true});

  const $=id=>document.getElementById(id);

  // mobile menu
  const menu=$('menu'), links=$('links');
  if(menu&&links){
    const nav=menu.closest('nav');
    const set=o=>{links.classList.toggle('open',o);nav.classList.toggle('open',o);menu.setAttribute('aria-expanded',o);menu.textContent=o?'✕':'☰';document.body.classList.toggle('noscroll',o)};
    menu.addEventListener('click',()=>set(!links.classList.contains('open')));
    nav.addEventListener('click',e=>{if(e.target===nav)set(false)}); // tap on the dimmed page
    // close only for the current page: closing while the next page loads leaves a dark strip at the top
    links.addEventListener('click',e=>{const x=e.target.closest('a');if(x&&x.pathname===location.pathname)set(false)});
    addEventListener('pageshow',e=>{if(e.persisted)set(false)}); // coming back with the back button
    document.addEventListener('keydown',e=>{if(e.key==='Escape'&&links.classList.contains('open')){set(false);menu.focus()}});
    window.addEventListener('resize',()=>{if(innerWidth>820)set(false)});
  }

  // count-up numbers: they start once, when they scroll into view (and not at all with reduced motion / Lite mode)
  document.querySelectorAll('.count').forEach(el=>{
    const to=+el.dataset.to;
    el.style.minWidth=String(to).length+'ch'; // reserve the final width so the label next to the number does not move
    if(zLite.on()||matchMedia('(prefers-reduced-motion: reduce)').matches||!('IntersectionObserver' in window)){el.textContent=to;return}
    const run=()=>{const t0=performance.now(),D=1000;const f=t=>{const p=Math.min(1,(t-t0)/D);el.textContent=Math.round(to*(1-Math.pow(1-p,3)));if(p<1)requestAnimationFrame(f)};requestAnimationFrame(f)};
    const io=new IntersectionObserver(es=>{if(es.some(e=>e.isIntersecting)){io.disconnect();run()}},{threshold:.4});
    io.observe(el);
  });

  // live clock + scroll-driven battery (home phone)
  const clock=$('clock'), sbar=$('sbar');
  if(clock&&sbar){
    const tick=()=>{const d=new Date(),t=(d.getHours()%12||12)+':'+String(d.getMinutes()).padStart(2,'0');if(clock.textContent!==t)clock.textContent=t};
    // the clock shows minutes only: wake up once, exactly when the minute changes
    let ck=0;const sched=()=>{ck=setTimeout(()=>{tick();sched()},60000-Date.now()%60000+30)};
    tick();sched();
    document.addEventListener('visibilitychange',()=>{clearTimeout(ck);if(!document.hidden){tick();sched()}});
    const pct=$('battPct'), ico=$('battIco');
    let queued=false,absY=0,bh=0;
    // measured only on load/resize/layout change: reading getBoundingClientRect on every scroll frame forces a layout
    const measure=()=>{const r=sbar.getBoundingClientRect();absY=r.top+scrollY;bh=r.height};
    const draw=()=>{
      queued=false;
      const y=absY-scrollY+bh/2;
      // full charge at screen centre, or at the closest point the page can reach
      const target=Math.min(innerHeight/2,absY+bh/2);
      const near=Math.max(0,1-Math.abs(y-target)/(innerHeight*.6));
      const v=Math.round(5+95*near);
      if(pct.textContent===v+'%')return; // skip repaint when unchanged
      pct.textContent=v+'%';
      ico.firstElementChild.style.width=v+'%';
      ico.className='bico'+(v<=20?' low':v<=50?' mid':'');
    };
    const queue=()=>{if(!queued){queued=true;requestAnimationFrame(draw)}};
    if(!zLite.on()){
      addEventListener('scroll',queue,{passive:true});
      addEventListener('resize',()=>{measure();queue()});
      addEventListener('load',()=>{measure();queue()});
      if('ResizeObserver' in window)new ResizeObserver(()=>{measure();queue()}).observe(document.body);
    }
    measure();draw();
  }

  // screenshot viewer
  const shots=$('shots');
  if(shots){
    let box,opener;
    // closing the viewer puts keyboard focus back on the thumbnail that opened it
    const close=()=>{if(box){box.remove();box=null;document.body.classList.remove('noscroll');if(opener){opener.focus();opener=null}}};
    shots.addEventListener('click',e=>{
      const img=e.target.closest('.shot')?.querySelector('img');if(!img)return;
      close();
      opener=e.target.closest('.shot');
      box=document.createElement('button');box.type='button';box.className='viewer';box.setAttribute('aria-label','Close picture');
      const big=new Image();big.decoding='async';big.fetchPriority='low';big.alt=img.alt;big.src=img.dataset.full||img.src;box.appendChild(big);if(big.decode)big.decode().catch(()=>{});
      box.addEventListener('click',close);
      document.body.appendChild(box);document.body.classList.add('noscroll');box.focus();
    });
    document.addEventListener('keydown',e=>{if(e.key==='Escape')close()});
  }

  // feature filter
  const tabs=$('tabs');
  if(tabs) tabs.addEventListener('click',e=>{
    const b=e.target.closest('.tab');if(!b)return;
    document.querySelectorAll('#tabs .tab').forEach(x=>x.classList.toggle('on',x===b));
    document.querySelectorAll('.feat').forEach(c=>c.classList.toggle('hide',b.dataset.f!=='all'&&!c.classList.contains(b.dataset.f)));
  });

  // stock vs zest
  const mode=$('mode');
  if(mode){
    const data={
      stock:[['UI Fluidity & Animation Curves','30Hz Standard'],['Flagship AI & Media Features','Locked / Missing'],['System Bloatware & Background Drain','High'],['Custom Zest Exclusives','None']],
      zest:[['UI Fluidity & Animation Curves','90Hz Flagship Physics'],['Flagship AI & Media Features','100% Unlocked & Patched'],['System Bloatware & Background Drain','Minimal (94% Cleaner)'],['Custom Zest Exclusives','Zest Hub + Kernel Profiles']]
    };
    const show=m=>{
      $('rows').replaceChildren(...data[m].map(r=>{
        const d=document.createElement('div'),s=document.createElement('span'),b=document.createElement('b');
        d.className='row';s.textContent=r[0];b.textContent=r[1];d.append(s,b);return d;
      }));
      mode.querySelectorAll('button').forEach(b=>b.classList.toggle('on',b.dataset.m===m));
    };
    mode.addEventListener('click',e=>{const b=e.target.closest('button');if(b)show(b.dataset.m)});
    show('zest');
  }
})();
