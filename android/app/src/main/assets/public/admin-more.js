// admin tools that need zestest
(function(){
const API=self.ZEST_CFG.API;
const $=id=>document.getElementById(id);
const el=(t,x,c)=>{const e=document.createElement(t);if(x!=null)e.textContent=x;if(c)e.className=c;return e};
async function api(path,method='GET',body){
  const pw=sessionStorage.getItem('zadm');if(!pw)throw zerr('login_first');
  const r=await fetch(new URL(path,API),{method,headers:{'Content-Type':'application/json',Authorization:'Bearer '+pw},body:body&&JSON.stringify(body)});
  if(!r.ok)throw zerr('err_status',{s:r.status});return r.json();
}
const say=(t,e)=>window.zsay(t,e);
const tel=(tag,key,cls)=>zbind(el(tag,null,cls),()=>zt(key));
const btn=(icon,key,fn)=>{const b=zbind(el('button',null,'btn sm'),()=>icon+' '+zt(key));b.type='button';b.onclick=async()=>{b.disabled=true;try{await fn()}catch(e){say(zmsg(e),true)}b.disabled=false};return b};
const field=(key,input)=>{const l=el('label');input.className='field';l.append(tel('span',key),input);return l};
const row=(...x)=>{const d=el('div',null,'row2');d.append(...x);return d};
const mk=(title,...kids)=>{const c=el('div',null,'card');c.dataset.admin='';c.append(tel('h2',title),...kids);return c};
const into=(id,...cards)=>$(id).append(...cards);
const pick=el('select',null,'field');
const banner=el('input'),channel=el('input'),note=el('input'),maint=el('input');
banner.maxLength=300;note.maxLength=80;channel.placeholder='@channel';channel.dir='ltr';maint.type='checkbox';
const ml=el('label');ml.append(tel('span','maint'),maint);
let releases=[];
const TPL=`🧢 **ProjectZesT !**
👤 **Owner:-** ZesT
📱 **Device Support:-** A235F
🎩 **Version:-** {name}
⚙️ **Base:-** {info}

💣 **Changelog:**
{changelog}

📃 **Notes:**
> - Use recommended recovery and ADB sideload to flash ProjectZesT or on TWRP

🐞 **Bugs:**
> - none

🐳 **Downloads:**
> [ROM Download]({link})

**Credit:**
> [BODA](https://t.me/A_BODA_0): For tester`;
const tpl=el('textarea'),text=el('textarea');
tpl.rows=text.rows=14;tpl.dir=text.dir='auto';
tpl.value=TPL;
try{tpl.value=localStorage.getItem('ztpl')||TPL}catch(e){}
tpl.oninput=()=>{try{localStorage.setItem('ztpl',tpl.value)}catch(e){}};
function fill(){
  const r=releases.find(x=>x.id===pick.value);if(!r)return say(()=>zt('no_selected'),true);
  const log=(r.changelog||'').split('\n').filter(l=>l.trim()).map(l=>'> • '+l.replace(/^\s*[-•]\s*/,'')).join('\n');
  const v={name:r.name,info:r.info||'',changelog:log||'> -',link:API+'dl/'+r.id};
  text.value=tpl.value.replace(/\{(name|info|changelog|link)\}/g,(_,k)=>v[k]);say(()=>zt('edit_then_publish'));
}
// everything loads by itself when the admin opens the panel
async function load(){
  const c=await api('admin/site');banner.value=c.banner;channel.value=c.channel;maint.checked=c.maint;
  const d=await api('admin/releases');releases=d.releases;pick.replaceChildren(...d.releases.map(r=>{const o=el('option',r.name);o.value=r.id;return o}));
}
async function save(){
  await api('admin/site','PUT',{banner:banner.value,channel:channel.value,maint:maint.checked});say(()=>zt('saved_ok'));
}
async function announce(){
  if(!note.value.trim()||!confirm(zt('confirm_announce')))return;
  await api('admin/announce','POST',{text:note.value});
  let cursor,n=0;do{const r=await api('admin/notify','POST',{cursor,topic:'news'});n+=r.sent;cursor=r.cursor}while(cursor);
  say(()=>zt('sent_to',{n}));note.value='';
}
async function publish(){
  if(!text.value.trim())return say(()=>zt('prepare_first'),true);
  if(!confirm(zt('confirm_publish')))return;
  const r=await api('admin/publish','POST',{text:text.value,image:new URL('post-cover.jpg',location.href).href});say(()=>r.ok?zt('published_ok'):zt('publish_fail',{e:reason(r.error)}),!r.ok);
}
const links=el('div'),logs=el('div');
// each line is a function, so it follows a language switch
const show=(box,lines)=>box.replaceChildren(...(lines.length?lines:[()=>zt('no_data')]).map(f=>{const p=zbind(el('p'),f);p.dir='auto';return p}));
// the Worker writes these texts in Arabic: translate the known ones, keep anything else as it is
const ERRS={'اسم القناة مش محفوظ':'no_channel','TG_TOKEN ناقص':'no_token','الرسالة فاضية':'empty_msg'};
const reason=x=>ERRS[x]?zt(ERRS[x]):x||zt('unknown_reason');
const LOGS=[['تعديل إعدادات الموقع','log_site'],['إشعار مخصص: ','log_announce'],['نشر في القناة: ','log_publish'],['عضو جديد: ','log_member'],['حذف عضو','log_delmember']];
const action=a=>{const m=LOGS.find(([ar])=>String(a).startsWith(ar));return m?zt(m[1])+a.slice(m[0].length):a};

into('sec-site',
  mk('site_h',field('banner_label',banner),ml,field('channel_label',channel),row(btn('💾','save',save))),
  mk('links_h',row(btn('🔗','check_links',async()=>show(links,(await api('admin/links')).map(x=>()=>`${x.ok?'✅':'⚠️'} ${x.name} (${x.status||zt('no_response')})`)))),links));
into('sec-publish',
  mk('channel_pub_h',tel('p','image_auto','muted'),field('release_label',pick),field('tpl_label',tpl),row(btn('↺','tpl_reset',()=>{tpl.value=TPL;tpl.oninput()})),
    row(btn('📝','prepare',fill)),field('msg_label',text),row(btn('📣','publish',publish))),
  mk('announce_h',field('announce_label',note),row(btn('🔔','send',announce))));
const sessions=el('div'), ar=document.documentElement.lang==='ar';
async function loadSessions(){
  const rows=await api('admin/sessions');
  sessions.replaceChildren(...(rows.length?rows.map(x=>{
    const d=el('div',null,'row2');d.style.alignItems='center';d.style.justifyContent='space-between';
    const info=el('div');info.style.minWidth='0';
    const name=el('b',(x.current?(ar?'هذا الجهاز':'This device'):(ar?'جهاز آخر':'Other device'))+(x.country?' · '+x.country:''));
    const ua=el('small',x.device||'Unknown device');ua.style.display='block';ua.style.overflowWrap='anywhere';
    const when=el('small',(ar?'آخر نشاط: ':'Last seen: ')+new Date(x.lastSeen).toLocaleString());when.style.display='block';
    info.append(name,ua,when);d.append(info);
    if(!x.current)d.append(btn('⛔',ar?'إلغاء الجلسة':'Revoke session',async()=>{if(!confirm(ar?'إلغاء الجلسة على هذا الجهاز؟':'Revoke this device session?'))return;await api('admin/sessions/'+encodeURIComponent(x.id),'DELETE');await loadSessions()}));
    return d;
  }):[el('p',ar?'لا توجد جلسات نشطة':'No active sessions','muted')]))
}
async function rotateSession(){
  const r=await api('admin/session/rotate','POST');
  sessionStorage.setItem('zadm',r.token);say(ar?'تم تدوير الجلسة وإبطال الرمز القديم':'Session rotated; old token revoked');await loadSessions();
}
into('sec-tools',
  mk('log_h',row(btn('📜','show_log',async()=>show(logs,(await api('admin/log')).filter(Boolean).map(x=>()=>new Date(x.t).toLocaleString(zloc())+' • '+action(x.action))))),logs),
  mk(ar?'الجلسات والأجهزة':'Sessions & devices',row(btn('↻',ar?'تحديث القائمة':'Refresh list',loadSessions),btn('🔁',ar?'تدوير جلستي الحالية':'Rotate this session',rotateSession)),sessions)
);


const member=el('input'),team=el('div'),role=el('select','', 'field'),teamSummary=el('p',null,'muted');member.maxLength=40;
const roleNames={editor:()=>document.documentElement.lang==='ar'?'محرر':'Editor',viewer:()=>document.documentElement.lang==='ar'?'مشاهد':'Viewer'};
for(const [value,label] of [['editor','role_editor'],['viewer','role_viewer']]){const o=el('option');o.value=value;o.textContent=zt(label);role.append(o)}
const roleLabel=x=>(roleNames[x]||roleNames.editor)();
async function showTeam(){
  const m=await api('admin/team');
  const editors=m.filter(x=>(x.role||'editor')==='editor').length,viewers=m.filter(x=>x.role==='viewer').length;
  teamSummary.textContent=document.documentElement.lang==='ar'?`إجمالي الأعضاء: ${m.length} · محررون: ${editors} · مشاهدون: ${viewers}`:`Total members: ${m.length} · Editors: ${editors} · Viewers: ${viewers}`;
  team.replaceChildren(...(m.length?m.map(x=>{
    const item=el('div',null,'team-member');
    const details=el('div',null,'team-member-info');details.append(el('b',x.name),el('small',roleLabel(x.role||'editor')));
    item.append(details,btn('❌','remove',async()=>{if(!confirm(zt('confirm_delete',{name:x.name})))return;await api('admin/team/'+x.id,'DELETE');await showTeam()}));return item;
  }):[tel('p','no_members','muted')]));
}
async function addMember(){
  if(!member.value.trim())return say(()=>zt('member_required'),true);
  const r=await api('admin/team','POST',{name:member.value,role:role.value});member.value='';
  prompt(zt('copy_member_pw'),r.token);await showTeam();
}
into('sec-team',mk('members_h',tel('p','members_p','muted'),teamSummary,team),
  mk('add_member_h',field('member_label',member),field('member_role',role),row(btn('➕','add',addMember))));

document.addEventListener('zadm:in',()=>{if(document.body.classList.contains('editor'))return;load().catch(e=>say(zmsg(e),true));showTeam().catch(()=>{});loadSessions().catch(()=>{})});
$('out').addEventListener('click',()=>{team.replaceChildren();links.replaceChildren();logs.replaceChildren();sessions.replaceChildren();text.value='';banner.value=channel.value='';maint.checked=false});
})();
