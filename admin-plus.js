// admin extras: browser only, reads from the existing Worker, no Worker changes
(function(){
const API=self.ZEST_CFG.API, DRAFT='zdraft', IDLE=15*60*1000;
const $=id=>document.getElementById(id), F=['f-name','f-info','f-url','f-log'];
const el=(t,x,c)=>{const e=document.createElement(t);if(x!=null)e.textContent=x;if(c)e.className=c;return e};
const say=(t,e)=>window.zsay(t,e);
const tel=(tag,key,cls,v)=>zbind(el(tag,null,cls),()=>zt(key,v));
const btn=(icon,key,fn,v)=>{const b=zbind(el('button',null,'btn sm'),()=>icon+' '+zt(key,v));b.type='button';b.onclick=async()=>{try{await fn()}catch(e){say(zmsg(e),true)}};return b};
async function get(path){
  const pw=sessionStorage.getItem('zadm');if(!pw)throw zerr('login_first');
  const r=await fetch(new URL(path,API),{headers:{Authorization:'Bearer '+pw}});
  if(!r.ok)throw zerr('load_fail',{s:r.status});
  return r.json();
}
function download(name,text,type){
  const a=el('a');a.href=URL.createObjectURL(new Blob([text],{type}));a.download=name;a.click();
  setTimeout(()=>URL.revokeObjectURL(a.href),1000);
}
const day=()=>new Date().toISOString().slice(0,10);

const chart=el('div'),pick=el('select',null,'field'),out=el('textarea',null,'field');
out.rows=8;out.readOnly=true;out.hidden=true;zbind(pick,()=>zt('pick_aria'),'aria-label');
let releases=[];

async function dashboard(){
  const d=await get('admin/releases');releases=d.releases;
  const total=releases.reduce((n,r)=>n+(r.dl||0),0),max=Math.max(1,...releases.map(r=>r.dl||0));
  const top=[...releases].sort((a,b)=>(b.dl||0)-(a.dl||0))[0];
  // the totals already live in the Command Center cards: here only the "most downloaded" line + a bar per release with its number and share
  chart.replaceChildren(zbind(el('p'),()=>top?zt('dash_top',{name:top.name}):''));
  releases.forEach(r=>{
    const n=r.dl||0,pct=total?Math.round(n/total*100):0;
    const row=el('div',null,'dl-row'),head=el('div',null,'dl-head'),track=el('div',null,'dl-track'),bar=el('div',null,'dl-bar');
    const nm=el('span',r.name);nm.dir='auto';
    head.append(nm,el('b',`${n.toLocaleString()} · ${pct}%`));
    bar.style.width=(n/max*100)+'%';track.append(bar);row.append(head,track);chart.append(row);
  });
  pick.replaceChildren(...releases.map((r,i)=>{const o=el('option',r.name);o.value=i;return o}));
  // where downloads came from (last 3 months, from ?ref= in the links): names are the same in every language
  try{const s=await get('admin/dl-refs'),parts=Object.entries(s.totals).filter(([,n])=>n>0).sort((a,b)=>b[1]-a[1]).map(([k,n])=>k+' '+n);if(parts.length)chart.append(el('p','📊 '+parts.join(' · '),'muted'))}catch(e){}
}
function duplicate(){
  const r=releases[pick.value];if(!r)return say(()=>zt('update_first'));
  if($('f-name').value&&!confirm(zt('confirm_replace')))return;
  if(!$('cancel').hidden)$('cancel').click();
  [r.name,r.info,r.url,r.changelog].forEach((v,i)=>$(F[i]).value=v||'');
  saveDraft();window.zgo('releases',true);scrollTo({top:0});say(()=>zt('copied_as_new'));
}
// preview and Telegram post use what is typed in the form
function post(){
  const [name,info,url,log]=F.map(i=>$(i).value.trim());
  if(!name)return say(()=>zt('name_first'));
  out.value=[`🚀 ${name}`,info,log&&`\n📝 ${zt('post_new')}\n${log}`,url&&`\n⬇️ ${zt('post_dl')}\n${url}`].filter(Boolean).join('\n');
  out.hidden=false;
}
async function copy(){if(!out.value)post();if(!out.value)return;await navigator.clipboard.writeText(out.value);say(()=>zt('copied'))}
async function backup(){
  const [r,s]=await Promise.all([get('admin/releases'),get('admin/suggestions')]);
  if(!Array.isArray(r.releases)||!Array.isArray(s))throw zerr('bad_backup');
  const payload={releases:r.releases,suggestions:s};
  const canonical=JSON.stringify(payload);
  const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(canonical));
  const checksum=[...new Uint8Array(digest)].map(x=>x.toString(16).padStart(2,'0')).join('');
  const envelope={format:'project-zest-admin-backup',version:1,createdAt:new Date().toISOString(),payload,checksum:{algorithm:'SHA-256',value:checksum}};
  download(`zest-admin-backup-${day()}.json`,JSON.stringify(envelope,null,2),'application/json');
}
async function csv(){
  const s=await get('admin/suggestions');
  // leading = + - @ would run as a formula in spreadsheet apps
  const q=v=>{v=String(v||'');if(/^[=+\-@\t\r]/.test(v))v="'"+v;return '"'+v.replace(/"/g,'""')+'"'};
  const rows=s.map(x=>[x.name,x.text,new Date(x.date).toISOString()].map(q).join(','));
  download(`zest-suggestions-${day()}.csv`,'\ufeff'+['name,text,date',...rows].join('\r\n'),'text/csv');
}
// restore releases from a backup file through the existing admin API
const file=el('input',null,'field');file.type='file';file.accept='.json,application/json';file.hidden=true;
async function restore(f){
  if(f.size>5*1024*1024)throw zerr('bad_backup');
  const parsed=JSON.parse(await f.text());
  let payload=parsed;
  if(parsed&&parsed.format==='project-zest-admin-backup'){
    if(parsed.version!==1||!parsed.payload||!parsed.checksum||parsed.checksum.algorithm!=='SHA-256')throw zerr('bad_backup');
    const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(JSON.stringify(parsed.payload)));
    const actual=[...new Uint8Array(digest)].map(x=>x.toString(16).padStart(2,'0')).join('');
    if(actual!==parsed.checksum.value)throw zerr('bad_backup');
    payload=parsed.payload;
  }
  const list=payload&&payload.releases;
  if(!Array.isArray(list)||list.length>500||!list.every(r=>r&&typeof r.name==='string'&&r.name.trim()&&typeof r.url==='string'&&/^https:\/\//i.test(r.url)))throw zerr('bad_backup');
  const now=(await get('admin/releases')).releases;
  const jobs=list.map(r=>{
    const old=now.find(x=>r.id&&x.id===r.id)||now.find(x=>x.name===r.name&&x.url===r.url);
    const body={name:r.name.trim(),info:typeof r.info==='string'?r.info:'',url:r.url,changelog:typeof r.changelog==='string'?r.changelog:''};
    if(old&&Object.keys(body).every(k=>(old[k]||'')===body[k]))return null;
    return {path:old?'admin/releases/'+encodeURIComponent(old.id):'admin/releases',method:old?'PUT':'POST',body};
  }).filter(Boolean);
  const adds=jobs.filter(j=>j.method==='POST').length,updates=jobs.length-adds,unchanged=list.length-jobs.length;
  const preview=`Backup preview\nTotal entries: ${list.length}\nNew releases: ${adds}\nUpdates: ${updates}\nUnchanged: ${unchanged}\nSuggestions: ${Array.isArray(payload.suggestions)?payload.suggestions.length:0} (exported only; not restored)\n\nContinue?`;
  if(!confirm(preview))return;
  if(!jobs.length)return say(()=>zt('nothing_restore'));
  await backup();
  let done=0;
  try{
    for(const j of jobs){
      const res=await fetch(new URL(j.path,API),{method:j.method,headers:{'Content-Type':'application/json',Authorization:'Bearer '+sessionStorage.getItem('zadm')},body:JSON.stringify(j.body)});
      if(!res.ok)throw zerr('restore_stopped',{s:res.status});
      const n=++done;say(()=>zt('restoring',{d:n,total:jobs.length}));
    }
    await dashboard();alert(zt('restore_done'));
  }catch(e){throw zerr('restore_partial',{msg:e.zt||e.message,d:done,total:jobs.length})}
}
file.onchange=async()=>{const f=file.files[0];file.value='';if(!f)return;try{await restore(f)}catch(e){say(zmsg(e),true)}};
const row=(...x)=>{const d=el('div',null,'row2');d.append(...x);return d};
const mk=(title,...kids)=>{const c=el('div',null,'card');c.append(tel('h2',title),...kids);return c};
const into=(id,...cards)=>$(id).append(...cards);
// home: download chart
into('sec-home',mk('downloads_h',row(btn('🔄','refresh',dashboard)),chart));
// releases: reuse an old release, and the trash
into('sec-releases',mk('copy_old_h',tel('p','copy_old_p','muted'),pick,row(btn('📄','copy_to_form',duplicate))));
// publish: Telegram-style post preview of what is typed in the release form
into('sec-publish',mk('quick_h',tel('p','quick_p','muted'),row(btn('👁️','preview_post',post),btn('📋','copy_post',copy)),out));
// sugs: export
into('sec-sugs',mk('export_h',row(btn('📑','sugs_csv',csv))));
// tools: backup + restore
into('sec-tools',mk('backup_h',tel('p','backup_p','muted'),row(btn('💾','dl_backup',backup),btn('♻️','restore_backup',()=>file.click())),file));
// trash: deleted releases are kept for 30 days
const bin=el('div');
async function showTrash(){
  const items=await get('admin/trash');
  bin.replaceChildren(...(items.length?items.map(r=>btn('↩️','restore_item',async()=>{
    const res=await fetch(new URL('admin/trash/'+r.id,API),{method:'POST',headers:{Authorization:'Bearer '+sessionStorage.getItem('zadm')}});
    if(!res.ok)throw zerr('restore_fail',{s:res.status});
    alert(zt('restored'));location.reload();
  },{name:r.name})):[tel('p','trash_empty','muted adm-empty')]));
}
const trash=mk('trash_h',tel('p','trash_p','muted'),row(btn('🗑️','show_trash',showTrash)),bin);
trash.dataset.admin='';into('sec-releases',trash);
document.addEventListener('zadm:in',()=>dashboard().catch(()=>{}));
document.addEventListener('zadm:loaded',()=>{if(sessionStorage.getItem('zadm'))dashboard().catch(()=>{})});

// draft autosave (new releases only)
function saveDraft(){
  if(!$('cancel').hidden)return;
  const v=F.map(i=>$(i).value);
  try{v.some(Boolean)?localStorage.setItem(DRAFT,JSON.stringify(v)):localStorage.removeItem(DRAFT)}catch(e){}
}
try{const v=JSON.parse(localStorage.getItem(DRAFT));if(v)F.forEach((i,n)=>$(i).value=v[n]||'')}catch(e){}
F.forEach(i=>$(i).addEventListener('input',saveDraft));
document.addEventListener('zadm:published',()=>{try{localStorage.removeItem(DRAFT)}catch(e){}});
// an open post preview follows the language
document.addEventListener('zadm:lang',()=>{if(!out.hidden&&$('f-name').value.trim())post()});

// deleting a release requires typing its name
$('list').addEventListener('click',e=>{
  const b=e.target.closest('button.danger');if(!b)return;
  const name=b.closest('.rel').querySelector('b').textContent;
  if(prompt(zt('confirm_type',{name}))!==name){e.stopPropagation();say(()=>zt('delete_cancelled'))}
},true);

// auto logout; timestamps also cover a phone that slept
let last=Date.now();
const check=()=>{if(!$('panel').hidden&&Date.now()-last>IDLE){$('out').click();out.value='';chart.replaceChildren();bin.replaceChildren();say('')}};
['pointerdown','keydown','input','scroll'].forEach(n=>addEventListener(n,()=>{check();last=Date.now()},{capture:true,passive:true}));
setInterval(check,30000);document.addEventListener('visibilitychange',check);
})();
