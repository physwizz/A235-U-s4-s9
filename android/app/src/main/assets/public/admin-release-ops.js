/* Release operations helpers. Uses the existing admin API; no new server-side publish path. */
(function(){
'use strict';
const $=id=>document.getElementById(id);
const ar=()=>document.documentElement.lang==='ar';
const t=(a,e)=>ar()?a:e;
const card=document.createElement('section');card.className='card release-ops';card.dataset.admin='';
const heading=document.createElement('h2');heading.textContent=t('مركز تجهيز الإصدار','Release readiness center');
const intro=document.createElement('p');intro.className='muted';intro.textContent=t('راجع بيانات الإصدار قبل نشره. الفحوصات محلية في هذه اللوحة ولا تنشر أو تغيّر بيانات الخادم.','Review the release before publishing. These checks run locally and do not publish or modify server data.');
const status=document.createElement('p');status.className='release-ops-status';status.setAttribute('role','status');
const shaWaiveLabel=document.createElement('label');shaWaiveLabel.className='release-ops-waive';
const shaWaive=document.createElement('input');shaWaive.type='checkbox';shaWaive.id='releaseShaWaive';
shaWaiveLabel.append(shaWaive,document.createTextNode(t('أؤكد أنني أؤجل إضافة SHA-256 لهذا الإصدار','I explicitly defer adding a SHA-256 checksum for this release')));
const checks=document.createElement('ul');checks.className='release-ops-checks';
const preview=document.createElement('pre');preview.className='release-ops-preview';preview.dir='auto';
const compareWrap=document.createElement('div');compareWrap.className='release-ops-compare';
const label=document.createElement('label');label.textContent=t('قارن مع إصدار سابق','Compare with previous release');
const select=document.createElement('select');select.className='field';select.id='releaseCompare';label.append(select);
const compare=document.createElement('div');compare.className='release-ops-diff';compare.setAttribute('aria-live','polite');compareWrap.append(label,compare);
card.append(heading,intro,status,checks,shaWaiveLabel,preview,compareWrap);
const formCard=$('sec-releases')?.querySelector('.card');
const listCard=$('list')?.closest('.card');
if(formCard&&listCard)listCard.before(card);
function value(id){return ($(id)?.value||'').trim()}
function state(){
 const name=value('f-name'),info=value('f-info'),url=value('f-url'),log=value('f-log'),sha=value('f-sha');
 let https=false;try{https=new URL(url).protocol==='https:'}catch{}
 return [
  [t('اسم الإصدار موجود','Release name provided'),!!name],
  [t('الوصف موجود','Release summary provided'),!!info],
  [t('رابط HTTPS صالح','Valid HTTPS download URL'),https],
  [t('سجل التغييرات موجود','Changelog provided'),!!log],
  [t('SHA-256 صالح أو تم تأجيله صراحةً','SHA-256 valid or explicitly deferred'),(sha? /^[a-f\d]{64}$/i.test(sha) : shaWaive.checked)]
 ];
}
function render(){
 const s=state(),ok=s.filter(x=>x[1]).length;
 status.textContent=t(`جاهزية الإصدار: ${ok} من ${s.length}` ,`Release readiness: ${ok} of ${s.length}`);
 status.dataset.ready=String(ok===s.length);
 checks.replaceChildren(...s.map(([name,pass])=>{const li=document.createElement('li');li.textContent=(pass?'✓ ':'○ ')+name;li.dataset.ok=String(pass);return li}));
 const name=value('f-name'),info=value('f-info'),url=value('f-url'),log=value('f-log');
 preview.textContent=[name||t('اسم الإصدار','Release name'),info,url, '',t('سجل التغييرات','Changelog'),log||t('لا يوجد سجل تغييرات بعد','No changelog yet')].filter((x,i)=>i!==3||log).join('\n');
}
function compareReleases(rows){
 const current={name:value('f-name'),info:value('f-info'),url:value('f-url'),changelog:value('f-log')};
 const old=rows.find(x=>x.id===select.value);
 compare.replaceChildren();if(!old){compare.textContent=t('اختر إصدارًا للمقارنة.','Choose a release to compare.');return}
 for(const [key,labelText] of [['name',t('الاسم','Name')],['info',t('الوصف','Summary')],['url',t('رابط التحميل','Download URL')],['changelog',t('سجل التغييرات','Changelog')]]){
  if((current[key]||'')===(old[key]||''))continue;
  const row=document.createElement('div');row.className='release-ops-diff-row';
  const b=document.createElement('b');b.textContent=labelText;
  const oldText=document.createElement('p');oldText.textContent=t('السابق: ','Previous: ')+(old[key]||'—');
  const newText=document.createElement('p');newText.textContent=t('الحالي: ','Current: ')+(current[key]||'—');
  row.append(b,oldText,newText);compare.append(row);
 }
 if(!compare.childNodes.length)compare.textContent=t('لا توجد اختلافات في الحقول المعروضة.','No differences in the displayed fields.');
}
let releases=[];
async function load(){
 const token=sessionStorage.getItem('zadm');if(!token)return;
 try{const api=self.ZEST_CFG?.API;if(!api)return;const r=await fetch(new URL('admin/releases',api),{headers:{Authorization:'Bearer '+token}});if(!r.ok)return;const data=await r.json();releases=data.releases||[];
  select.replaceChildren();const first=document.createElement('option');first.value='';first.textContent=t('— اختر إصدارًا —','— Select a release —');select.append(first);
  releases.forEach(x=>{const o=document.createElement('option');o.value=x.id;o.textContent=x.name;select.append(o)});
  compareReleases(releases);
 }catch{}
}
select.addEventListener('change',()=>compareReleases(releases));
shaWaive.addEventListener('change',render);
['f-name','f-info','f-url','f-log','f-sha'].forEach(id=>$(id)?.addEventListener('input',()=>{render();compareReleases(releases)}));
window.zestReleasePreflight=()=>{
 render();const failed=state().filter(x=>!x[1]);
 if(failed.length){status.focus?.();window.zsay?.(t('لا يمكن المتابعة: أكمل فحوصات جاهزية الإصدار أولًا.','Cannot continue: complete the release readiness checks first.'),true);card.scrollIntoView({behavior:'smooth',block:'center'});return false}
 return confirm(t('اجتازت البيانات الفحوصات المحلية. هل تريد متابعة النشر باستخدام آلية النشر الحالية؟','Local checks passed. Continue using the existing publish flow?'));
};
document.addEventListener('zadm:in',()=>{load();render()});document.addEventListener('zadm:loaded',load);
render();
})();
