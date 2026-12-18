// admin panel: the password is exchanged once for a short-lived session token (zs_..., 15 min, renewed on every call).
// Only the token is kept (sessionStorage); the real password is never stored or sent again.
(function(){
const API=self.ZEST_CFG.API;
const $=id=>document.getElementById(id);
let pw='';try{pw=sessionStorage.getItem('zadm')||''}catch(e){}
let editing=null, pendingReleaseKey='', pendingReleasePayload='';
const tok=()=>{try{return sessionStorage.getItem('zadm')||pw}catch(e){return pw}};
// every API answer carries a fresh token: keep the newest one so the session slides while you work
{const _f=window.fetch.bind(window);window.fetch=async(...a)=>{const r=await _f(...a);const t=r.headers.get('X-Zest-Token');if(t){pw=t;try{sessionStorage.setItem('zadm',t)}catch(e){}}return r}}

const el=(tag,text,cls)=>{const e=document.createElement(tag);if(text!=null)e.textContent=text;if(cls)e.className=cls;return e};
let msgT;
const tel=(tag,key,cls)=>zbind(el(tag,null,cls),()=>zt(key));
// the form heading and button depend on whether a release is being edited
function titles(){zbind($('ftitle'),()=>zt('new_release'));zbind($('save'),()=>zt('publish'))}
titles();
// text may be a string, or a function that returns it in the current language
function say(text,err){const m=$('msg');clearTimeout(msgT);m.hidden=!text;m.className='note'+(err?' err':'');zbind(m,typeof text==='function'?text:()=>text||'');if(text&&!err)msgT=setTimeout(()=>{m.hidden=true},7000)}
window.zsay=say;
// tabs: the active one is kept in the URL hash so a refresh stays on the same page
const TABS=[...document.querySelectorAll('#tabs [data-tab]')].map(b=>b.dataset.tab);
function go(name,focus){
  if(!TABS.includes(name)||(document.body.classList.contains('editor')&&document.querySelector('#tabs [data-tab="'+name+'"][data-admin]')))name='home';
  document.querySelectorAll('.adm-sec').forEach(s=>s.hidden=s.id!=='sec-'+name);
  document.querySelectorAll('#tabs [data-tab]').forEach(b=>{const on=b.dataset.tab===name;b.classList.toggle('on',on);b.setAttribute('aria-selected',on);if(on&&focus)b.scrollIntoView({inline:'center',block:'nearest'})});
  if(location.hash!=='#'+name)history.replaceState(null,'','#'+name);
  document.dispatchEvent(new CustomEvent('zadm:tab',{detail:name}));
}
window.zgo=go;
document.addEventListener('click',e=>{const t=e.target.closest('[data-tab],[data-go]');if(t&&t.closest('#panel')){go(t.dataset.tab||t.dataset.go,true);scrollTo({top:0})}});
addEventListener('hashchange',()=>{if(!$('panel').hidden)go(location.hash.slice(1))});
$('tabs').addEventListener('keydown',e=>{
  const current=e.target.closest('[role="tab"]');if(!current)return;
  const tabs=[...$('tabs').querySelectorAll('[role="tab"]')].filter(b=>!b.hidden&&getComputedStyle(b).display!=='none');
  const i=tabs.indexOf(current);let next=null;
  if(e.key==='ArrowRight'||e.key==='ArrowDown')next=tabs[(i+1)%tabs.length];
  if(e.key==='ArrowLeft'||e.key==='ArrowUp')next=tabs[(i-1+tabs.length)%tabs.length];
  if(e.key==='Home')next=tabs[0];if(e.key==='End')next=tabs[tabs.length-1];
  if(next){e.preventDefault();next.focus();go(next.dataset.tab,true)}
});
// editors (team members) can only use part of the API: hide the admin-only pages for them
async function detectRole(){
  try{const r=await fetch(new URL('admin/site',API),{headers:{Authorization:'Bearer '+tok()}});document.body.classList.toggle('editor',r.status===403)}catch(e){}
}
async function enter(){
  $('login').hidden=true;$('panel').hidden=false;await detectRole();go(location.hash.slice(1)||'home');
  document.dispatchEvent(new CustomEvent('zadm:in'));
}
async function api(path,method='GET',body,reauth,extraHeaders={}){
  // sensitive actions ask for the password again (sent as X-Reauth, never stored)
  const again=reauth?prompt(zt('reauth')):'';if(reauth&&!again)throw zerr('retry');
  const r=await fetch(new URL(path,API),{method,headers:{'Content-Type':'application/json',Authorization:'Bearer '+tok(),...(again?{'X-Reauth':again}:{}),...extraHeaders},body:body?JSON.stringify(body):undefined});
  const j=await r.json().catch(()=>({}));
  if(r.status===428)throw zerr('reauth_bad');
  if(r.status===401){logout();throw zerr('bad_pw')}
  if(r.status===500&&j.error==='ADMIN_PASSWORD missing')throw zerr('no_admin_pw')
  if(r.status===429)throw zerr('too_many');
  if(!r.ok){const m=String(j.error||'');
    if(m.startsWith('name required'))throw zerr('name_required');
    if(m.startsWith('url must be')||m==='bad url')throw zerr('need_https');
    if(m==='bad sha256')throw zerr('bad_sha');
    if(m){const e=new Error(m);e.zt=()=>m;throw e}
    throw zerr('retry')}
  return j;
}
function logout(){const t=tok();if(t)fetch(new URL('admin/session',API),{method:'DELETE',headers:{Authorization:'Bearer '+t}}).catch(()=>{});pw='';try{sessionStorage.removeItem('zadm')}catch(e){}$('panel').hidden=true;$('login').hidden=false;document.body.classList.remove('editor');document.dispatchEvent(new CustomEvent('zadm:out'));say('')}
async function login(){
  // phones add spaces / capital letters: clean up the password, and a team code (zm_...) is always lowercase
  let cred=$('pw').value.trim();if(!cred)return;if(/^zm_/i.test(cred))cred=cred.toLowerCase();
  try{
    const otp=$('otp').value.trim();
    const r=await fetch(new URL('admin/session',API),{method:'POST',headers:{Authorization:'Bearer '+cred,'Content-Type':'application/json'},body:JSON.stringify(otp?{otp}:{})});
    const j=await r.json().catch(()=>({}));
    if(r.status===429)throw zerr('too_many');
    // 2FA is on: the same form asks for the code from the authenticator app
    if(r.status===401&&(j.error==='otp_required'||j.error==='bad_otp')){$('otp-w').hidden=false;$('otp').value='';$('otp').focus();throw zerr(j.error==='bad_otp'?'bad_otp':'otp_needed')}
    if(r.status===500&&j.error==='ADMIN_PASSWORD missing')throw zerr('no_admin_pw');
    if(!r.ok||!j.token)throw zerr('bad_pw');
    pw=j.token;try{sessionStorage.setItem('zadm',pw)}catch(e){}
    cred='';$('pw').value='';$('otp').value='';$('otp-w').hidden=true;
    await load();say('');await enter()}
  catch(e){say(zmsg(e),true)}
}
async function load(){
  const d=await api('admin/releases');
  const total=d.releases.reduce((n,r)=>n+(r.dl||0),0);
  zbind($('stats'),()=>zt('stats',{r:d.releases.length,d:total.toLocaleString(zloc()),s:d.subs.toLocaleString(zloc()),tg:zt(d.tg?'tg_on':'tg_off')}));
  const list=$('list');list.replaceChildren();
  if(!d.releases.length)list.appendChild(tel('p','no_releases','muted'));
  d.releases.forEach(r=>{
    const row=el('div','','rel');
    const nm=el('b',r.name);nm.dir='auto';
    row.append(nm,zbind(el('small'),()=>[r.info,`⬇ ${(r.dl||0).toLocaleString(zloc())}`,new Date(r.date).toLocaleDateString(zloc())].filter(Boolean).join(' • ')));
    row.dataset.search=(r.name+' '+(r.info||'')).toLocaleLowerCase();
    const a=el('div','','row2');
    const ed=tel('button','edit','btn sm'),del=tel('button','del','btn sm danger');ed.type=del.type='button';
    ed.onclick=()=>edit(r);
    del.onclick=async()=>{if(!confirm(zt('confirm_delete',{name:r.name})))return;try{await api('admin/releases/'+r.id,'DELETE');say(()=>zt('deleted'));await load()}catch(e){say(zmsg(e),true)}};
    a.append(ed,del);row.appendChild(a);list.appendChild(row);
  });
  filterReleases();loadSugs();document.dispatchEvent(new CustomEvent('zadm:loaded'));
}
function filterReleases(){
  const q=($('releaseQ')?.value||'').trim().toLocaleLowerCase();
  document.querySelectorAll('#list .rel').forEach(row=>{row.hidden=!!q&&!row.dataset.search.includes(q)});
}
$('releaseQ')?.addEventListener('input',filterReleases);
let allSugs=[];
// search box + CSV export for the suggestions list (built once, above the list)
function sugTools(box){
  if($('sugQ'))return;
  const ar=document.documentElement.lang==='ar',bar=el('div','','row2');
  const q=el('input','','field');q.id='sugQ';q.type='search';q.placeholder=ar?'بحث في الاقتراحات (اضغط /)':'Search suggestions (press /)';q.setAttribute('aria-label',q.placeholder);q.style.flex='1';
  q.addEventListener('input',()=>{const v=q.value.trim().toLowerCase();box.querySelectorAll('.sug').forEach(d=>{d.hidden=!!v&&!d.textContent.toLowerCase().includes(v)})});
  const x=el('button',ar?'تصدير CSV':'Export CSV','btn sm');x.type='button';
  x.onclick=()=>{
    const cell=v=>{v=String(v==null?'':v);if(/^[=+\-@\t\r]/.test(v))v="'"+v;return '"'+v.replace(/"/g,'""')+'"'};
    const rows=[['name','date','text'],...allSugs.map(s=>[s.name||'',new Date(s.date).toISOString(),s.text])];
    const url=URL.createObjectURL(new Blob(['\ufeff'+rows.map(r=>r.map(cell).join(',')).join('\r\n')],{type:'text/csv;charset=utf-8'}));
    const a=document.createElement('a');a.href=url;a.download='suggestions.csv';document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),1000);
  };
  bar.append(q,x);box.parentNode.insertBefore(bar,box);
}
document.addEventListener('keydown',e=>{
  if(e.key!=='/'||e.ctrlKey||e.metaKey||e.altKey)return;
  const t=e.target;if(t&&(/^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName)||t.isContentEditable))return;
  const q=$('sugQ');if(q&&q.offsetParent){e.preventDefault();q.focus()}
});
async function loadSugs(){
  const box=$('sugs');
  try{
    if(window.admUI&&!box.children.length)box.replaceChildren(window.admUI.skeleton(3));
    const s=await api('admin/suggestions');box.replaceChildren();allSugs=s;sugTools(box);
    if(!s.length)box.appendChild(tel('p','no_sugs','muted adm-empty'));
    s.forEach(x=>{
      const d=el('div','','sug');const body=el('div',x.text);body.dir='auto';
      d.append(zbind(el('small'),()=>(x.name||zt('no_name'))+' • '+new Date(x.date).toLocaleString(zloc())),body);
      const b=tel('button','del','btn sm danger');b.type='button';b.style.marginTop='6px';
      b.onclick=async()=>{try{await api('admin/suggestions/'+encodeURIComponent(x.key),'DELETE');loadSugs()}catch(e){say(zmsg(e),true)}};
      d.appendChild(b);box.appendChild(d);
    });
    window.admUI&&window.admUI.paginate(box,20,$('sugQ'));
  }catch(e){box.replaceChildren(zbind(el('p',null,'muted'),e.zt||(()=>e.message)))}
}
function edit(r){
  editing=r.id;zbind($('ftitle'),()=>zt('edit_title',{name:r.name}));
  $('f-name').value=r.name;$('f-info').value=r.info||'';$('f-url').value=r.url;$('f-log').value=r.changelog||'';$('f-sha').value=r.sha256||'';$('f-size').value=r.size?Math.round(r.size/1e4)/100:'';
  $('f-notify-w').hidden=true;$('cancel').hidden=false;zbind($('save'),()=>zt('save_edit'));go('releases',true);scrollTo({top:0,behavior:'smooth'});
}
function reset(){
  editing=null;titles();['f-name','f-info','f-url','f-log','f-sha','f-size'].forEach(i=>$(i).value='');
  $('f-notify-w').hidden=false;$('cancel').hidden=true;
}
async function pushAll(release){
  let cursor,sent=0,gone=0;
  do{
    const r=await api('admin/notify','POST',{cursor,release});
    sent+=r.sent;gone+=r.gone;cursor=r.cursor;say(()=>zt('sending',{n:sent}));
  }while(cursor);
  say(()=>zt(gone?'sent_gone':'sent',{n:sent,g:gone}));
}
async function save(){
  if(!editing && window.zestReleasePreflight && !window.zestReleasePreflight())return;
  const body={name:$('f-name').value,info:$('f-info').value,url:$('f-url').value,changelog:$('f-log').value,sha256:$('f-sha').value,size:Math.round(parseFloat($('f-size').value||'0')*1e6)||0};
  $('save').disabled=true;
  try{
    if(editing){await api('admin/releases/'+editing,'PUT',body);say(()=>zt('saved'));}
    else{
      const payload=JSON.stringify(body);
      if(!pendingReleaseKey||pendingReleasePayload!==payload){pendingReleaseKey=crypto.randomUUID();pendingReleasePayload=payload;}
      const made=await api('admin/releases','POST',body,false,{'Idempotency-Key':pendingReleaseKey});
      pendingReleaseKey='';pendingReleasePayload='';say(()=>zt('published'));document.dispatchEvent(new CustomEvent('zadm:published'));
      if($('f-notify').checked)await pushAll(made&&made.id);
    }
    reset();await load();
  }catch(e){say(zmsg(e),true)}
  $('save').disabled=false;
}
$('go').onclick=login;[$('pw'),$('otp')].forEach(i=>i.addEventListener('keydown',e=>{if(e.key==='Enter')login()}));
$('save').onclick=save;$('cancel').onclick=reset;$('out').onclick=logout;
$('outAll').onclick=async()=>{if(!confirm(zt('logout_all')+'?'))return;try{await api('admin/session/revoke-all','POST',undefined,true)}catch(e){say(zmsg(e),true);return}logout()};
$('push').onclick=async()=>{if(!confirm(zt('confirm_push')))return;try{await pushAll()}catch(e){say(zmsg(e),true)}};
$('tgset').onclick=async()=>{try{const r=await api('admin/tg/setup','POST');say(()=>zt('tg_ready',{bot:r.bot}))}catch(e){say(zmsg(e),true)}};
$('tgtest').onclick=async()=>{try{const r=await api('admin/tg/test','POST');say(()=>zt(r.ok?'tg_sent':'tg_not'),!r.ok);await load()}catch(e){say(zmsg(e),true)}};
if(pw)load().then(enter).catch(()=>{});
})();
