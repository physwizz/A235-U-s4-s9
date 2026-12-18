// Admin panel: "Community Projects" tab. Add / edit / delete the projects shown in the app menu (GET /projects).
(function(){
const API=self.ZEST_CFG.API;
const $=id=>document.getElementById(id);
const ar=document.documentElement.lang==='ar',bt=(a,e)=>ar?a:e;
const el=(t,x,c)=>{const e=document.createElement(t);if(x!=null)e.textContent=x;if(c)e.className=c;return e};
const sec=$('sec-projects');if(!sec)return;
async function api(path,method='GET',body){
  const pw=sessionStorage.getItem('zadm');if(!pw)throw new Error(bt('سجّل الدخول الأول','Sign in first'));
  const r=await fetch(new URL(path,API),{method,headers:{'Content-Type':'application/json',Authorization:'Bearer '+pw},body:body&&JSON.stringify(body)});
  const j=await r.json().catch(()=>({}));
  if(!r.ok)throw new Error(j.error||('HTTP '+r.status));
  return j;
}
const say=(t,e)=>window.zsay&&window.zsay(()=>t,e);
const field=(label,input)=>{const l=el('label');input.className='field';l.append(el('span',label),input);return l};
const btn=(icon,label,fn,cls)=>{const b=el('button',icon+' '+label,'btn sm'+(cls?' '+cls:''));b.type='button';b.onclick=async()=>{b.disabled=true;try{await fn()}catch(e){say(e.message,true)}b.disabled=false};return b};

const title=el('input'),url=el('input'),image=el('input'),author=el('input'),tag=el('input'),desc=el('textarea');
title.maxLength=80;url.type='url';url.dir='ltr';url.placeholder='https://...';image.type='url';image.dir='ltr';image.placeholder='https://.../cover.webp';
author.maxLength=60;tag.maxLength=30;desc.maxLength=600;desc.rows=4;desc.dir='auto';
tag.placeholder=bt('مثال: Kernel / Theme / Tool','e.g. Kernel / Theme / Tool');
let editing=null,projects=[];
const formTitle=el('h2',bt('مشروع جديد','New project'));
const saveBtn=btn('💾',bt('نشر المشروع','Publish project'),save,'p');
const cancelBtn=btn('✖',bt('إلغاء التعديل','Cancel edit'),async()=>reset());cancelBtn.hidden=true;
const actions=el('div',null,'row2');actions.append(saveBtn,cancelBtn);
const form=el('div',null,'card');form.dataset.admin='';
form.append(formTitle,
  field(bt('اسم المشروع','Project name'),title),
  field(bt('وصف قصير','Short description'),desc),
  field(bt('رابط المشروع (https)','Project link (https)'),url),
  field(bt('رابط صورة الغلاف (اختياري)','Cover image link (optional)'),image),
  field(bt('اسم صاحب المشروع (اختياري)','Author (optional)'),author),
  field(bt('التصنيف (اختياري)','Tag (optional)'),tag),
  actions);
const list=el('div'),listCard=el('div',null,'card');listCard.dataset.admin='';
listCard.append(el('h2',bt('مشاريع المجتمع','Community projects')),list);
sec.append(form,listCard);

function reset(){editing=null;title.value=url.value=image.value=author.value=tag.value=desc.value='';formTitle.textContent=bt('مشروع جديد','New project');saveBtn.lastChild&&(saveBtn.textContent='💾 '+bt('نشر المشروع','Publish project'));cancelBtn.hidden=true}
function edit(p){editing=p.id;title.value=p.title;url.value=p.url;image.value=p.image||'';author.value=p.author||'';tag.value=p.tag||'';desc.value=p.description||'';formTitle.textContent=bt('تعديل المشروع','Edit project');saveBtn.textContent='💾 '+bt('حفظ التعديل','Save changes');cancelBtn.hidden=false;form.scrollIntoView({behavior:'smooth',block:'start'})}
async function save(){
  const b={title:title.value,description:desc.value,url:url.value,image:image.value,author:author.value,tag:tag.value};
  if(!b.title.trim())return say(bt('اكتب اسم المشروع','Enter the project name'),true);
  if(!/^https:\/\//i.test(b.url.trim()))return say(bt('الرابط لازم يبدأ بـ https://','The link must start with https://'),true);
  if(editing)await api('admin/projects/'+editing,'PUT',b);else await api('admin/projects','POST',b);
  say(bt('تم الحفظ ✅','Saved ✅'));reset();await load();
}
function draw(){
  list.replaceChildren(...(projects.length?projects.map(p=>{
    const item=el('div',null,'team-member');
    const info=el('div',null,'team-member-info');
    info.append(el('b',p.title),el('small',[p.tag,p.author].filter(Boolean).join(' · ')||p.url));
    const acts=el('div',null,'row2');
    acts.append(btn('✏️',bt('تعديل','Edit'),async()=>edit(p)),btn('🗑️',bt('حذف','Delete'),async()=>{
      if(!confirm(bt('تحذف المشروع "'+p.title+'"؟','Delete project "'+p.title+'"?')))return;
      await api('admin/projects/'+p.id,'DELETE');if(editing===p.id)reset();await load();
    }));
    item.append(info,acts);return item;
  }):[el('p',bt('لسه مفيش مشاريع. ضيف أول مشروع من فوق.','No projects yet. Add the first one above.'),'muted')]));
}
async function load(){projects=(await api('admin/projects')).projects||[];draw()}
document.addEventListener('zadm:in',()=>{if(document.body.classList.contains('editor'))return;load().catch(e=>say(e.message,true))});
document.getElementById('out')&&$('out').addEventListener('click',()=>{list.replaceChildren();reset()});
})();
