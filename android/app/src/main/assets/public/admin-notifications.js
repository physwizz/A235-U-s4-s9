/* Project Zest Admin Notifications & Automation (Phase 5)
 * Read-only monitoring of existing health/audit endpoints. Browser-local preferences only;
 * no server scheduler, new credentials, or background delivery is introduced.
 */
(function(){
'use strict';
const $=id=>document.getElementById(id),API=self.ZEST_CFG?.API;
const ar=()=>/^ar/i.test(document.documentElement.lang||'');
const L=(a,e)=>ar()?a:e;
const make=(tag,text,cls)=>{const n=document.createElement(tag);if(text!=null)n.textContent=String(text);if(cls)n.className=cls;return n};
const target=$('sec-notifications');if(!target)return;
const KEY='zest.admin.notifications.v1';
let prefs={browser:false,auto:true};
try{prefs={...prefs,...JSON.parse(localStorage.getItem(KEY)||'{}')}}catch{}
const status=make('p',L('سجّل الدخول لعرض التنبيهات.','Sign in to view alerts.'),'muted');status.setAttribute('role','status');status.setAttribute('aria-live','polite');
const list=make('div',null,'an-list'),history=make('div',null,'an-list');
const autoLabel=make('label',null,'an-setting'),auto=make('input');auto.type='checkbox';auto.checked=!!prefs.auto;autoLabel.append(auto,make('span',L('تحديث تلقائي كل 5 دقائق أثناء فتح اللوحة','Auto-refresh every 5 minutes while the panel is open')));
const browserBtn=make('button',L('🔔 تفعيل إشعارات المتصفح','🔔 Enable browser notifications'),'btn sm');browserBtn.type='button';
const refresh=make('button',L('↻ تحديث الآن','↻ Refresh now'),'btn sm');refresh.type='button';
const exportBtn=make('button',L('⬇ تصدير تقرير CSV','⬇ Export CSV report'),'btn sm');exportBtn.type='button';
const controls=make('div',null,'row2');controls.append(refresh,browserBtn,exportBtn);
const top=make('section',null,'card an-card');top.append(make('h2',L('مركز التنبيهات','Notification Center')),status,autoLabel,controls,list);
const audit=make('section',null,'card an-card');audit.append(make('h2',L('ملخص نشاط الإدارة','Admin activity digest')),history);
target.append(top,audit);
let latest=[];
function savePrefs(){try{localStorage.setItem(KEY,JSON.stringify(prefs))}catch{}}
function addItem(host,title,detail,state){const item=make('article',null,'an-item');item.dataset.state=state||'neutral';item.append(make('b',title),make('small',detail||''));host.append(item)}
function stamp(v){const n=Number(v);return Number.isFinite(n)&&n>0?new Date(n).toLocaleString():L('غير متاح','Unavailable')}
async function get(path,token){const r=await fetch(new URL(path,API),token?{headers:{Authorization:'Bearer '+token}}:undefined);const d=await r.json().catch(()=>({}));if(!r.ok)throw new Error(d.error||('HTTP '+r.status));return d}
function notifyIfChanged(items){
 if(!prefs.browser||!('Notification'in window)||Notification.permission!=='granted')return;
 const fingerprint=items.map(x=>x.key).sort().join('|');let previous='';try{previous=localStorage.getItem(KEY+'.fingerprint')||''}catch{}
 if(fingerprint&&fingerprint!==previous&&previous){new Notification('Project Zest Admin',{body:L('تم رصد تنبيه جديد في حالة النظام.','A new system health alert was detected.')})}
 try{localStorage.setItem(KEY+'.fingerprint',fingerprint)}catch{}
}
async function load(){
 const token=sessionStorage.getItem('zadm');if(!token){status.textContent=L('سجّل الدخول لعرض التنبيهات.','Sign in to view alerts.');list.replaceChildren();history.replaceChildren();return}
 if(!API){status.textContent=L('إعداد API غير متاح.','API configuration unavailable.');return}
 refresh.disabled=true;status.textContent=L('جارٍ فحص النظام…','Checking system…');list.replaceChildren();history.replaceChildren();
 const [health,auditData]=await Promise.allSettled([get('health'),get('admin/audit',token)]);
 const alerts=[];
 if(health.status==='fulfilled'){
  const h=health.value||{},b=h.backup,c=h.cron_age_min;
  if(!h.ok)alerts.push({key:'health',title:L('فحص صحة النظام فشل','System health check failed'),detail:L('تحقق من التخزين والمهمة الدورية.','Review storage and scheduled-job status.'),state:'bad'});
  if(!h.kv)alerts.push({key:'kv',title:L('خدمة التخزين KV غير متاحة','KV storage unavailable'),detail:L('تعذر تأكيد اتصال التخزين.','Storage connectivity could not be confirmed.'),state:'bad'});
  if(c==null||c>180)alerts.push({key:'cron',title:L('المهمة الدورية متأخرة أو غير مسجلة','Scheduled job overdue or unrecorded'),detail:c==null?L('لا يوجد وقت تشغيل مسجل.','No run time is recorded.'):L('آخر تشغيل منذ ','Last run was ')+c+L(' دقيقة',' minutes ago'),state:c==null?'warn':'bad'});
  if(!b)alerts.push({key:'backup-missing',title:L('بيانات النسخ الاحتياطي غير متاحة','Backup telemetry unavailable'),detail:L('تحقق من إعداد النسخ الاحتياطي.','Review backup configuration.'),state:'warn'});
  else if(!b.ok)alerts.push({key:'backup-failed',title:L('آخر نسخة احتياطية فشلت','Latest backup failed'),detail:L('راجع سجل النسخ الاحتياطي.','Review the backup log.'),state:'bad'});
  if(!alerts.length)alerts.push({key:'healthy',title:L('كل المؤشرات ضمن النطاق','All indicators look healthy'),detail:L('لم يُرصد تحذير في آخر فحص.','No warning was detected in the latest check.'),state:'ok'});
 }else alerts.push({key:'health-unreachable',title:L('تعذر الوصول إلى فحص الصحة','Health endpoint unreachable'),detail:health.reason?.message||'Network error',state:'bad'});
 latest=alerts;alerts.forEach(x=>addItem(list,x.title,x.detail,x.state));notifyIfChanged(alerts.filter(x=>x.state==='bad'||x.state==='warn'));
 if(auditData.status==='fulfilled'){
  const rows=Array.isArray(auditData.value)?auditData.value.slice(0,12):[];
  if(rows.length)rows.forEach(x=>addItem(history,`${x.m||''} ${x.p||''}`.trim(),`${stamp(x.t)} · ${x.cc||'—'} · HTTP ${x.s||'—'}`,'neutral'));
  else addItem(history,L('لا توجد أحداث إدارية مسجلة','No admin events recorded'),'', 'neutral');
 }else addItem(history,L('تعذر تحميل سجل الإدارة','Could not load admin audit'),auditData.reason?.message||'', 'warn');
 status.textContent=L('آخر فحص: ','Last checked: ')+new Date().toLocaleTimeString();refresh.disabled=false;
}
refresh.addEventListener('click',()=>load().catch(e=>{status.textContent=e.message;refresh.disabled=false}));
auto.addEventListener('change',()=>{prefs.auto=auto.checked;savePrefs()});
browserBtn.addEventListener('click',async()=>{if(!('Notification'in window)){status.textContent=L('المتصفح لا يدعم إشعارات النظام.','This browser does not support notifications.');return}const p=await Notification.requestPermission();prefs.browser=p==='granted';savePrefs();status.textContent=p==='granted'?L('تم تفعيل إشعارات المتصفح لهذا المتصفح.','Browser notifications enabled for this browser.'):L('لم يتم منح إذن الإشعارات.','Notification permission was not granted.')});
exportBtn.addEventListener('click',()=>{const rows=[['type','title','detail','state'],...latest.map(x=>['health',x.title,x.detail,x.state])];const csv=rows.map(r=>r.map(v=>'"'+String(v??'').replace(/"/g,'""')+'"').join(',')).join('\r\n');const url=URL.createObjectURL(new Blob(['\ufeff'+csv],{type:'text/csv;charset=utf-8'}));const a=make('a');a.href=url;a.download='project-zest-admin-alerts.csv';a.click();URL.revokeObjectURL(url)});
let timer=null;
function start(){if(timer)clearInterval(timer);if(prefs.auto&&sessionStorage.getItem('zadm'))timer=setInterval(()=>{if(sessionStorage.getItem('zadm'))load().catch(()=>{})},300000)}
document.addEventListener('zadm:in',()=>{load().catch(e=>status.textContent=e.message);start()});
document.addEventListener('zadm:loaded',()=>{if(sessionStorage.getItem('zadm'))start()});
document.addEventListener('zadm:tab',e=>{if(e.detail==='notifications')load().catch(err=>status.textContent=err.message)});
document.addEventListener('zadm:out',()=>{if(timer)clearInterval(timer);timer=null;list.replaceChildren();history.replaceChildren();latest=[];status.textContent=L('تم تسجيل الخروج.','Signed out.')});
auto.checked=!!prefs.auto;
})();
