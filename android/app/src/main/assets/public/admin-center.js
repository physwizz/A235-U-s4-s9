// Zest Admin Center: live operational metrics and a privacy-safe security overview.
(function(){
'use strict';
const API=self.ZEST_CFG.API,$=id=>document.getElementById(id);
const ar=()=>/^ar/i.test(document.documentElement.lang||'');
const L=(a,e)=>ar()?a:e;
const el=(tag,text,cls)=>{const n=document.createElement(tag);if(text!=null)n.textContent=String(text);if(cls)n.className=cls;return n};
const card=(title,body)=>{const c=el('section',null,'card ac-card');c.append(el('h2',title));if(body)c.append(body);return c};
const row=(...nodes)=>{const n=el('div',null,'ac-row');n.append(...nodes);return n};
const button=(label,fn)=>{const b=el('button',label,'btn sm');b.type='button';b.addEventListener('click',fn);return b};
const stamp=t=>Number.isFinite(+t)&&+t>0?new Date(+t).toLocaleString():L('غير متاح','Unavailable');
async function api(path,method='GET'){
  const token=sessionStorage.getItem('zadm');if(!token)throw new Error(L('سجّل الدخول أولاً','Please sign in first'));
  const r=await fetch(new URL(path,API),{method,headers:{Authorization:'Bearer '+token}});
  const data=await r.json().catch(()=>({}));
  if(!r.ok)throw new Error(data.error||('HTTP '+r.status));
  return data;
}
const home=$('sec-home'),security=$('sec-security');
const metrics=el('div',null,'ac-metrics'),homeStatus=el('p',L('جارٍ تحميل مؤشرات الموقع…','Loading site metrics…'),'muted');
const refreshHome=button(L('↻ تحديث','↻ Refresh'),()=>loadHome());
const homeCard=card(L('مركز التحكم','Command Center'),row(homeStatus,refreshHome));homeCard.append(metrics);home.prepend(homeCard);
function metric(label,value,detail){const n=el('article',null,'ac-metric');n.append(el('span',label),el('b',value),el('small',detail||''));return n}
async function loadHome(){
  refreshHome.disabled=true;homeStatus.textContent=L('جارٍ تحديث البيانات…','Refreshing data…');
  const [r,s]=await Promise.allSettled([api('admin/releases'),api('admin/suggestions')]);
  metrics.replaceChildren();
  if(r.status==='fulfilled'){
    const releases=r.value.releases||[],downloads=releases.reduce((n,x)=>n+(Number(x.dl)||0),0);
    metrics.append(metric(L('الإصدارات','Releases'),releases.length,L('إجمالي الإصدارات المنشورة','Published releases')),
      metric(L('التحميلات','Downloads'),downloads.toLocaleString(),L('إجمالي التحميلات المسجلة','Recorded total downloads')),
      metric(L('المشتركون','Subscribers'),(Number(r.value.subs)||0).toLocaleString(),L('اشتراكات الإشعارات','Notification subscribers')));
    homeStatus.textContent=L('آخر تحديث: ','Last updated: ')+new Date().toLocaleTimeString();
  }else homeStatus.textContent=L('تعذر تحميل مؤشرات الإصدارات. ','Could not load release metrics. ')+r.reason.message;
  if(s.status==='fulfilled')metrics.append(metric(L('الاقتراحات الواردة','Incoming suggestions'),(Array.isArray(s.value)?s.value.length:0),L('اقتراحات بانتظار المراجعة','Suggestions awaiting review')));
  else metrics.append(metric(L('الاقتراحات','Suggestions'),L('غير متاح','Unavailable'),L('تعذر تحميلها','Could not load')));
  refreshHome.disabled=false;
}
const secStatus=el('p',L('اعرض الجلسات والتغييرات الإدارية الأخيرة. لا يتم عرض عناوين IP أو محتوى خاص.','Review active sessions and recent admin changes. IP addresses and private content are not shown.'),'muted');
const sessionList=el('div',null,'ac-list'),auditList=el('div',null,'ac-list'),loginInfo=el('p',L('جارٍ التحميل…','Loading…'),'muted');
const refreshSec=button(L('↻ تحديث مركز الأمان','↻ Refresh Security Center'),()=>loadSecurity());
const sessionCard=card(L('الجلسات النشطة','Active sessions'),row(refreshSec));sessionCard.append(sessionList);
const loginCard=card(L('آخر محاولات الدخول','Recent sign-in activity'),loginInfo);
const auditCard=card(L('سجل تغييرات الإدارة','Admin change audit'),auditList);
security.append(secStatus,sessionCard,loginCard,auditCard);
function showEmpty(host,text){host.replaceChildren(el('p',text,'muted'))}
async function loadSecurity(){
  refreshSec.disabled=true;secStatus.textContent=L('جارٍ جلب بيانات الأمان…','Loading security data…');
  const [sessions,audit,last]=await Promise.allSettled([api('admin/sessions'),api('admin/audit'),api('admin/last-login')]);
  if(sessions.status==='fulfilled'){
    const list=sessions.value||[];sessionList.replaceChildren();
    if(!list.length)showEmpty(sessionList,L('لا توجد جلسات نشطة.','No active sessions.'));
    list.forEach(x=>{
      const item=el('article',null,'ac-list-item'),info=el('div');
      info.append(el('b',(x.current?L('هذا الجهاز','This device'):L('جهاز آخر','Other device'))+(x.country?' · '+x.country:'')),el('small',x.device||L('جهاز غير معروف','Unknown device')),el('small',L('آخر نشاط: ','Last active: ')+stamp(x.lastSeen)));
      item.append(info);
      if(!x.current){const revoke=button(L('إلغاء الجلسة','Revoke'),async()=>{if(!confirm(L('إلغاء الجلسة على هذا الجهاز؟','Revoke this device session?')))return;revoke.disabled=true;try{await api('admin/sessions/'+encodeURIComponent(x.id),'DELETE');await loadSecurity()}catch(e){revoke.disabled=false;secStatus.textContent=e.message}});revoke.classList.add('danger');item.append(revoke)}
      sessionList.append(item);
    });
  }else showEmpty(sessionList,L('تعذر تحميل الجلسات. تحقق من صلاحية المالك.','Could not load sessions. Check owner permissions.'));
  if(last.status==='fulfilled'){
    const v=last.value||{},parts=[];
    if(v.ok)parts.push(L('ناجح: ','Success: ')+stamp(v.ok.t)+(v.ok.cc?' · '+v.ok.cc:''));
    if(v.fail)parts.push(L('فاشل: ','Failed: ')+stamp(v.fail.t)+(v.fail.cc?' · '+v.fail.cc:''));
    loginInfo.textContent=parts.join(' — ')||L('لا توجد محاولات مسجلة.','No sign-in attempts recorded.');
  }else loginInfo.textContent=L('تعذر تحميل سجل الدخول.','Could not load sign-in activity.');
  if(audit.status==='fulfilled'){
    const entries=(audit.value||[]).slice(0,10);auditList.replaceChildren();
    if(!entries.length)showEmpty(auditList,L('لا توجد تغييرات إدارية مسجلة بعد.','No admin changes recorded yet.'));
    entries.forEach(x=>{const d=el('article',null,'ac-list-item');d.append(el('b',(x.m||'')+' '+(x.p||'')),el('small',stamp(x.t)+' · '+(x.cc||'??')+' · HTTP '+(x.s||'')));auditList.append(d)});
  }else showEmpty(auditList,L('تعذر تحميل سجل التغييرات.','Could not load the audit log.'));
  secStatus.textContent=L('بيانات الأمان لا تعرض كلمات مرور أو رموز جلسات أو عناوين IP.','Security data excludes passwords, session tokens and IP addresses.');
  refreshSec.disabled=false;
}
document.addEventListener('zadm:in',()=>{loadHome().catch(()=>{});if(!document.body.classList.contains('editor'))loadSecurity().catch(()=>{})});
document.addEventListener('zadm:tab',e=>{if(e.detail==='security'&&!document.body.classList.contains('editor'))loadSecurity().catch(()=>{})});
document.addEventListener('zadm:loaded',()=>{if(sessionStorage.getItem('zadm'))loadHome().catch(()=>{})});
document.addEventListener('zadm:out',()=>{metrics.replaceChildren();sessionList.replaceChildren();auditList.replaceChildren();loginInfo.textContent=''});
})();
