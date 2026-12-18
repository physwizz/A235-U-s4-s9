// Performance Center UI. Reads browser diagnostics only; exports only after a user action.
(()=>{
  const $=id=>document.getElementById(id),fmt=(v,unit='ms')=>v==null?'—':unit==='s'?(v/1000).toFixed(2)+' s':unit==='score'?Number(v).toFixed(3):Math.round(v)+' ms';
  const clamp=(v,max)=>Math.max(0,Math.min(100,(Number(v)||0)/max*100));
  const setMetric=(id,value,bar,max,unit)=>{$(id).textContent=fmt(value,unit);$(bar).style.width=clamp(value,max)+'%'};
  const perf=()=>window.ZestPerf&&ZestPerf.snapshot?ZestPerf.snapshot():{};
  function render(){
    const p=perf(),m=p.metrics||{},r=window.ZestRUM&&ZestRUM.snapshot?ZestRUM.snapshot():{};
    $('mode').textContent=p.mode==='lite'?'Lite mode':'Balanced mode';$('modeReason').textContent=p.mode==='lite'?'Reduced effects are active':'Standard visual experience is active';
    setMetric('lcp',m.lcp,'lcpBar',5000,'ms');setMetric('inp',m.inp,'inpBar',500,'ms');setMetric('cls',m.cls,'clsBar',.25,'score');setMetric('fcp',m.paint,'fcpBar',4000,'ms');
    $('connection').textContent=[p.effectiveType||'Unknown',p.downlink?`${p.downlink} Mbps`:''].filter(Boolean).join(' · ');$('memory').textContent=navigator.deviceMemory?`${navigator.deviceMemory} GB`:'Unavailable';$('cores').textContent=navigator.hardwareConcurrency||'Unavailable';$('longtasks').textContent=m.longTasks??0;
    const good=(m.lcp==null||m.lcp<=2500)&&(m.cls==null||m.cls<=.1)&&(m.inp==null||m.inp<=200);$('health').textContent=good?'Within target / pending':'Needs attention';$('health').style.color=good?'#4ade80':'#fbbf24';
    $('adaptive').checked=!!(window.ZestFlags&&ZestFlags.is('adaptiveLite'));$('rumConsent').checked=!!r.enabled;$('rumStatus').textContent=r.enabled?'Local history is enabled. Daily aggregates stay on this device for up to 14 days.':'Live metrics are temporary and are not saved unless you opt in.';
  }
  $('adaptive').addEventListener('change',e=>{if(window.ZestFlags)ZestFlags.set('adaptiveLite',e.target.checked);render()});
  $('rumConsent').addEventListener('change',e=>{if(!window.ZestRUM)return;if(e.target.checked)ZestRUM.enable();else ZestRUM.disable();render()});
  $('refresh').addEventListener('click',render);
  $('export').addEventListener('click',()=>{const payload=JSON.stringify({exportedAt:new Date().toISOString(),performance:perf(),rum:window.ZestRUM?ZestRUM.export():null},null,2);const a=document.createElement('a'),url=URL.createObjectURL(new Blob([payload],{type:'application/json'}));a.href=url;a.download='zest-performance-'+new Date().toISOString().slice(0,10)+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)});
  $('clear').addEventListener('click',()=>{if(!window.ZestRUM)return;ZestRUM.clear();$('rumStatus').textContent='Local daily history cleared.'});
  render();addEventListener('zperfmode',render);addEventListener('zfeaturechange',render);addEventListener('pageshow',render);
})();
