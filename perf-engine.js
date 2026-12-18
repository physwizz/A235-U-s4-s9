(()=>{
  const nav=navigator,conn=nav.connection||{},root=document.documentElement;
  const reduced=()=>{try{return matchMedia('(prefers-reduced-motion: reduce)').matches}catch(_){return false}};
  const constrained=()=>window.ZestFlags&&!window.ZestFlags.is('adaptiveLite')?false:conn.saveData===true||/^(slow-2g|2g|3g)$/.test(conn.effectiveType||'')||(conn.downlink>0&&conn.downlink<1.5)||(nav.deviceMemory>0&&nav.deviceMemory<=2)||/ZestLowRam/.test(nav.userAgent)||(nav.hardwareConcurrency>0&&nav.hardwareConcurrency<=4)||reduced();
  let mode=constrained()?'lite':'balanced',longTaskStreak=0,lastChange=0;
  const metrics={lcp:null,cls:0,inp:null,longTasks:0,totalLongTaskMs:0,slowResources:0,jsErrors:0,unhandledRejections:0,resourceErrors:0,navigation:null,paint:null,memory:null,memoryPressureEvents:0};
  let pressureUntil=0;
  const interactions=new Map();
  let clsSessionValue=0,clsSessionStart=0,clsLastShift=0,clsMax=0;
  const debug=new URLSearchParams(location.search).has('perf');
  const apply=()=>{root.dataset.perfMode=mode;root.classList.toggle('z-perf-lite',mode==='lite');try{dispatchEvent(new CustomEvent('zperfmode',{detail:{mode}}))}catch(_){}};
  const set=(next,reason,force=false)=>{if(next===mode||(!force&&Date.now()-lastChange<5000))return;mode=next;lastChange=Date.now();apply();if(debug)console.info('[Zest perf mode]',mode,reason||'')};
  const memoryPressure=()=>{metrics.memoryPressureEvents++;pressureUntil=Date.now()+60000;set('lite','memory pressure',true);try{dispatchEvent(new CustomEvent('zmemorypressure',{detail:{until:pressureUntil}}))}catch(_){}};
  const observe=(type,fn)=>{if(!('PerformanceObserver'in window))return;try{const o=new PerformanceObserver(list=>{for(const e of list.getEntries())fn(e)});o.observe({type,buffered:true})}catch(_){}};
  observe('longtask',e=>{metrics.longTasks++;metrics.totalLongTaskMs=Math.round(metrics.totalLongTaskMs+(e.duration||0));if(e.duration>=120)longTaskStreak++;else longTaskStreak=Math.max(0,longTaskStreak-1);if(longTaskStreak>=3)set('lite','repeated long tasks')});
  observe('largest-contentful-paint',e=>{metrics.lcp=Math.round(e.startTime)});
  observe('layout-shift',e=>{if(e.hadRecentInput)return;const now=e.startTime||0;if(!clsSessionStart||now-clsLastShift>1000||now-clsSessionStart>5000)clsSessionValue=0,clsSessionStart=now;clsSessionValue+=e.value||0;clsLastShift=now;clsMax=Math.max(clsMax,clsSessionValue);metrics.cls=+clsMax.toFixed(4)});
  observe('event',e=>{if(!e.interactionId||!Number.isFinite(e.duration))return;interactions.set(e.interactionId,Math.max(interactions.get(e.interactionId)||0,e.duration));if(interactions.size>200)interactions.delete(interactions.keys().next().value);const values=[...interactions.values()].sort((a,b)=>a-b);const rank=Math.max(0,Math.ceil(values.length*.98)-1);metrics.inp=Math.round(values[rank]||0)});
  observe('resource',e=>{if(e.duration>2000)metrics.slowResources++});
  observe('paint',e=>{if(e.name==='first-contentful-paint')metrics.paint=Math.round(e.startTime)});
  addEventListener('error',e=>{if(e&&e.target&&e.target!==window){metrics.resourceErrors++;return}if(e&&(e.message||e.error))metrics.jsErrors++},true);
  addEventListener('unhandledrejection',()=>{metrics.unhandledRejections++});
  const updateNavigation=()=>{const n=performance.getEntriesByType&&performance.getEntriesByType('navigation')[0];if(n)metrics.navigation={responseStart:Math.round(n.responseStart),domContentLoaded:Math.round(n.domContentLoadedEventEnd),load:Math.round(n.loadEventEnd)}};
  updateNavigation();addEventListener('load',updateNavigation,{once:true});
  const sampleMemory=()=>{const m=performance.memory;if(m)metrics.memory={usedMB:Math.round(m.usedJSHeapSize/1048576),limitMB:Math.round(m.jsHeapSizeLimit/1048576)};return metrics.memory};
  const health=()=>{const failed=(metrics.lcp>2500?1:0)+(metrics.inp>200?1:0)+(metrics.cls>.1?1:0)+(metrics.longTasks>10?1:0)+(metrics.jsErrors?1:0)+(metrics.resourceErrors?1:0)+(metrics.unhandledRejections?1:0);return {status:failed?'attention':metrics.lcp==null&&metrics.inp==null?'pending':'healthy',failed}};
  apply();
  addEventListener('memorypressure',memoryPressure);
  if(conn&&conn.addEventListener)conn.addEventListener('change',()=>set(constrained()?'lite':'balanced','connection change'));
  addEventListener('zfeaturechange',e=>{if(e.detail&&e.detail.name==='adaptiveLite')set(constrained()?'lite':'balanced','adaptive setting changed',true)});
  addEventListener('pageshow',()=>{if(mode==='lite'&&!constrained()&&longTaskStreak===0&&Date.now()>pressureUntil)set('balanced','page restored')});
  addEventListener('visibilitychange',()=>{if(!document.hidden&&Date.now()>pressureUntil&&!constrained()&&longTaskStreak===0)set('balanced','tab visible')});
  const snapshot=()=>{sampleMemory();updateNavigation();return {mode,longTaskStreak,downlink:conn.downlink||null,effectiveType:conn.effectiveType||null,saveData:!!conn.saveData,health:health(),metrics:{...metrics,memory:metrics.memory&&{...metrics.memory}}}};
  // Shared runtime policy: cosmetic work should pause on hidden tabs and constrained devices.
  const canRunDecorative=()=>!document.hidden&&mode==='balanced'&&!reduced();
  const scheduleIdle=(fn,timeout=1200)=>{
    if(typeof fn!=='function'||document.hidden)return null;
    if('requestIdleCallback'in window)return {kind:'idle',id:requestIdleCallback(()=>{if(!document.hidden)fn()}, {timeout})};
    return {kind:'timeout',id:setTimeout(()=>{if(!document.hidden)fn()},Math.min(timeout,250))};
  };
  const cancelIdle=task=>{if(!task)return;if(task.kind==='idle'&&'cancelIdleCallback'in window)cancelIdleCallback(task.id);else clearTimeout(task.id)};
  window.ZestRuntime={canRunDecorative,scheduleIdle,cancelIdle,isBackground:()=>document.hidden};
  window.ZestPerf={mode:()=>mode,isLite:()=>mode==='lite',snapshot,reportMemoryPressure:memoryPressure,recheck:()=>set(constrained()?'lite':'balanced','manual recheck',true)};
  if(debug){const report=()=>console.info('[Zest performance snapshot]',snapshot());if(document.readyState==='complete')setTimeout(report,0);else addEventListener('load',()=>setTimeout(report,0),{once:true});}
})();
