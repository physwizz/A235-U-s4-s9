/* Project Zest Admin System Intelligence Center.
 * Uses the existing public /health and /version endpoints plus the owner-only admin audit API.
 * No new server routes, secrets, IP addresses, or private payloads are exposed here.
 */
(function(){
'use strict';
const $=id=>document.getElementById(id);
const API=self.ZEST_CFG?.API;
const ar=()=>/^ar/i.test(document.documentElement.lang||'');
const L=(a,e)=>ar()?a:e;
const node=(tag,text,cls)=>{const n=document.createElement(tag);if(text!=null)n.textContent=String(text);if(cls)n.className=cls;return n};
const card=(title)=>{const n=node('section',null,'card si-card');n.append(node('h2',title));return n};
const grid=node('div',null,'si-grid');
const status=node('p',L('جارٍ انتظار تسجيل الدخول…','Waiting for sign-in…'),'muted si-status');status.setAttribute('role','status');status.setAttribute('aria-live','polite');
const refresh=node('button',L('↻ تحديث المؤشرات','↻ Refresh indicators'),'btn sm');refresh.type='button';
const top=card(L('مركز ذكاء النظام','System Intelligence Center'));const topRow=node('div',null,'si-top-row');topRow.append(status,refresh);top.append(topRow,grid);
const incidents=card(L('ملخص الحالة والتنبيهات','Health summary & alerts'));const incidentList=node('div',null,'si-events');incidents.append(incidentList);
const activity=card(L('آخر تغييرات الإدارة','Recent admin activity'));const auditList=node('div',null,'si-events');activity.append(auditList);
const target=$('sec-system');if(!target)return;target.append(top,incidents,activity);
const stamp=value=>{const n=Number(value);return Number.isFinite(n)&&n>0?new Date(n).toLocaleString():L('غير متاح','Unavailable')};
function metric(label,value,detail,state){const item=node('article',null,'si-metric');item.dataset.state=state||'neutral';item.append(node('span',label),node('b',value),node('small',detail||''));return item}
function event(text,state){const item=node('div',null,'si-event');item.dataset.state=state||'neutral';item.append(node('span',text));return item}
async function get(path,token){const response=await fetch(new URL(path,API),token?{headers:{Authorization:'Bearer '+token}}:undefined);const body=await response.json().catch(()=>({}));if(!response.ok)throw new Error(body.error||('HTTP '+response.status));return body}
function ageLabel(minutes){if(minutes==null)return L('لم تُسجل بعد','Not recorded yet');if(minutes<60)return L(`منذ ${minutes} دقيقة`,` ${minutes} minutes ago`);const hours=Math.round(minutes/60);return L(`منذ ${hours} ساعة`,` ${hours} hours ago`)}
async function load(){
 if(!API){status.textContent=L('إعداد عنوان API غير متاح.','API configuration is unavailable.');return}
 const token=sessionStorage.getItem('zadm');if(!token){status.textContent=L('سجّل الدخول لعرض مؤشرات النظام.','Sign in to view system indicators.');return}
 refresh.disabled=true;status.textContent=L('جارٍ تحديث المؤشرات…','Refreshing indicators…');grid.replaceChildren();incidentList.replaceChildren();auditList.replaceChildren();
 const [health,version,audit]=await Promise.allSettled([get('health'),get('version'),get('admin/audit',token)]);
 if(health.status==='fulfilled'){
  const h=health.value||{},cron=h.cron_age_min,backup=h.backup;
  grid.append(metric(L('الحالة العامة','Overall status'),h.ok?L('سليم','Healthy'):L('يحتاج مراجعة','Needs attention'),L('فحص نقطة الصحة العامة','Public health endpoint'),h.ok?'ok':'bad'));
  grid.append(metric('KV',h.kv?L('متصل','Available'):L('غير متاح','Unavailable'),L('فحص اتصال التخزين','Storage connectivity'),h.kv?'ok':'bad'));
  grid.append(metric(L('المهمة الدورية','Scheduled job'),ageLabel(cron),L('آخر تشغيل مسجل','Last recorded run'),cron!=null&&cron<=180?'ok':'warn'));
  grid.append(metric(L('النسخ الاحتياطي','Backup'),backup?(backup.ok?L('آخر نسخة ناجحة','Last run successful'):L('آخر نسخة فاشلة','Last run failed')):L('لا توجد بيانات','No data'),backup?L(`العمر: ${backup.age_h} ساعة`,`Age: ${backup.age_h} hours`):L('لم يُسجل تشغيل نسخة احتياطية','No backup run recorded'),backup?(backup.ok?'ok':'bad'):'warn'));
  if(!h.ok)incidentList.append(event(L('فحص الصحة العام لم ينجح. راجع KV وحالة المهمة الدورية.','Public health check failed. Review KV and scheduled-job status.'),'bad'));
  if(cron==null)incidentList.append(event(L('لا يوجد وقت تشغيل دوري مسجل حتى الآن.','No scheduled-job run has been recorded yet.'),'warn'));
  else if(cron>180)incidentList.append(event(L('المهمة الدورية أقدم من الحد المتوقع (3 ساعات).','The scheduled job is older than the expected 3-hour window.'),'bad'));
  if(backup&&!backup.ok)incidentList.append(event(L('آخر عملية نسخ احتياطي مسجلة فشلت.','The last recorded backup operation failed.'),'bad'));
  if(!backup)incidentList.append(event(L('لا تتوفر بيانات نسخ احتياطي؛ تحقق من إعدادات R2 وBACKUP.','No backup telemetry is available; check R2 and BACKUP configuration.'),'warn'));
  if(!incidentList.childNodes.length)incidentList.append(event(L('لا توجد مؤشرات تحذير في آخر فحص.','No warning indicators in the latest check.'),'ok'));
 }else{
  grid.append(metric(L('الحالة العامة','Overall status'),L('غير متاح','Unavailable'),health.reason.message,'bad'));
  incidentList.append(event(L('تعذر الوصول إلى نقطة /health.','Could not reach the /health endpoint.'),'bad'));
 }
 if(version.status==='fulfilled'){
  const v=version.value||{};grid.append(metric(L('إصدار الخادم','Worker version'),v.version||L('غير معروف','Unknown'),v.worker||'Worker','neutral'));
 }else grid.append(metric(L('إصدار الخادم','Worker version'),L('غير متاح','Unavailable'),version.reason.message,'warn'));
 if(audit.status==='fulfilled'){
  const rows=Array.isArray(audit.value)?audit.value.slice(0,8):[];
  if(rows.length)rows.forEach(x=>{const d=node('div',null,'si-event');d.append(node('b',`${x.m||''} ${x.p||''}`.trim()),node('small',`${stamp(x.t)} · ${x.cc||'—'} · HTTP ${x.s||'—'}`));auditList.append(d)});
  else auditList.append(event(L('لا توجد تغييرات إدارية مسجلة.','No admin changes recorded.'),'neutral'));
 }else auditList.append(event(L('تعذر تحميل سجل الإدارة؛ قد لا تتوفر صلاحية المالك.','Could not load admin audit; owner permission may be required.'),'warn'));
 status.textContent=L('تم تحديث المؤشرات: ','Indicators updated: ')+new Date().toLocaleTimeString();refresh.disabled=false;
}
refresh.addEventListener('click',()=>load().catch(e=>{status.textContent=e.message;refresh.disabled=false}));
document.addEventListener('zadm:in',()=>load().catch(e=>{status.textContent=e.message;refresh.disabled=false}));
document.addEventListener('zadm:tab',e=>{if(e.detail==='system')load().catch(err=>{status.textContent=err.message;refresh.disabled=false})});
document.addEventListener('zadm:out',()=>{grid.replaceChildren();incidentList.replaceChildren();auditList.replaceChildren();status.textContent=L('تم تسجيل الخروج.','Signed out.')});
})();
