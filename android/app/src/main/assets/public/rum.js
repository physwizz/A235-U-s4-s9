// Privacy-first Real User Monitoring. Collection stays in memory unless the visitor explicitly opts in.
// No cookies, fingerprinting, user identifiers, network beacons, or automatic telemetry uploads.
(()=>{
  const KEY='zest-rum-v1',DAY=864e5,MAX_DAYS=14;
  const data={started:Date.now(),lcp:null,cls:0,inp:null,fcp:null,longTasks:0,longTaskMs:0,navigation:null,errors:0};
  let enabled=false,closed=false,maxEvent=0;
  const safe=(fn)=>{try{return fn()}catch(_){return null}};
  const read=()=>safe(()=>JSON.parse(localStorage.getItem(KEY)||'{}'))||{};
  const write=v=>safe(()=>localStorage.setItem(KEY,JSON.stringify(v)));
  const observe=(type,fn)=>{if(!('PerformanceObserver'in window))return;try{const o=new PerformanceObserver(list=>{if(!closed)for(const e of list.getEntries())fn(e)});o.observe({type,buffered:true})}catch(_){}};
  observe('largest-contentful-paint',e=>{data.lcp=Math.round(e.startTime)});
  observe('layout-shift',e=>{if(!e.hadRecentInput)data.cls=+(data.cls+e.value).toFixed(4)});
  observe('event',e=>{if(e.interactionId&&e.duration>maxEvent){maxEvent=e.duration;data.inp=Math.round(maxEvent)}});
  observe('paint',e=>{if(e.name==='first-contentful-paint')data.fcp=Math.round(e.startTime)});
  observe('longtask',e=>{data.longTasks++;data.longTaskMs=Math.round(data.longTaskMs+e.duration)});
  const nav=()=>{const n=performance.getEntriesByType&&performance.getEntriesByType('navigation')[0];if(n)data.navigation={ttfb:Math.round(n.responseStart),domReady:Math.round(n.domContentLoadedEventEnd),load:Math.round(n.loadEventEnd)}};
  nav();addEventListener('load',nav,{once:true});
  addEventListener('error',()=>{data.errors=Math.min(100,data.errors+1)});
  addEventListener('unhandledrejection',()=>{data.errors=Math.min(100,data.errors+1)});
  const snapshot=()=>({...data,durationMs:Date.now()-data.started,enabled});
  const aggregate=()=>{
    if(!enabled)return false;
    const day=new Date().toISOString().slice(0,10),all=read(),row=all[day]||{sessions:0,lcpTotal:0,lcpCount:0,clsTotal:0,inpTotal:0,inpCount:0,longTasks:0,errors:0};
    row.sessions++;if(data.lcp!=null){row.lcpTotal+=data.lcp;row.lcpCount++}row.clsTotal+=data.cls;if(data.inp!=null){row.inpTotal+=data.inp;row.inpCount++}row.longTasks+=data.longTasks;row.errors+=data.errors;all[day]=row;
    for(const k of Object.keys(all).sort().slice(0,-MAX_DAYS))delete all[k];return write(all)!==null;
  };
  const api={snapshot,enable(){enabled=true;safe(()=>localStorage.setItem('zest-rum-consent','yes'));return true},disable(){enabled=false;safe(()=>localStorage.removeItem('zest-rum-consent'));return true},aggregate,history(){return enabled?read():{}},clear(){safe(()=>localStorage.removeItem(KEY));return true},export(){return JSON.stringify({version:1,exportedAt:new Date().toISOString(),current:snapshot(),history:api.history()},null,2)}};
  enabled=safe(()=>localStorage.getItem('zest-rum-consent')==='yes')===true;
  addEventListener('pagehide',()=>{if(enabled)aggregate();closed=true});
  addEventListener('pageshow',()=>{closed=false});
  window.ZestRUM=api;
})();
