// Live chat client. Server: zestest (Durable Object + WebSocket).
(()=>{
const WS_URL=self.ZEST_CFG.WS;
const $=id=>document.getElementById(id);
const list=$('list'),inp=$('inp'),send=$('send'),status=$('status'),typing=$('typing'),down=$('down'),downN=$('downN');
const store={get:k=>{try{return localStorage.getItem(k)}catch(_){return null}},set:(k,v)=>{try{localStorage.setItem(k,v)}catch(_){}}};
// sessionStorage can throw in private mode too
const sess={get:k=>{try{return sessionStorage.getItem(k)}catch(_){return null}},set:(k,v)=>{try{sessionStorage.setItem(k,v)}catch(_){}},del:k=>{try{sessionStorage.removeItem(k)}catch(_){}}};
const COLORS=['#ff7b7b','#ffb85c','#e8d44d','#6ee7a0','#4fd1e6','#6aa3ff','#b794ff','#ff8ad4'];
let uid=store.get('zc_uid');if(!uid){uid=(crypto.randomUUID?crypto.randomUUID():String(Math.random()).slice(2)+Date.now());store.set('zc_uid',uid)}
let nick=store.get('zc_nick')||'',color=store.get('zc_color');
if(!color){color=COLORS[Math.floor(Math.random()*COLORS.length)];store.set('zc_color',color)}
const EMO=['👍','❤️','😂','😮','😢','🔥'];
let myPid='',ws,retry=0,timer=0,isAdmin=false,replyTo=null,lastDay='',lastUid=null,unseen=0,typers=new Map(),lastTypingSent=0,banned=false,kickTimer=0,groupInfo=null,msgs=new Map();
const profs=new Map(),asked=new Set();
// texts for the new features go through zt() (lang.js): English key -> the chosen language
// Arabic for the texts that the dictionary file does not have
const AR={'Pick a name':'اختار اسمك','This is how others will see you. No sign-up needed.':'ده الاسم اللي الناس هتشوفك بيه. من غير تسجيل.','Join chat':'ادخل الشات','Your name':'اسمك','Name':'الاسم','Bio':'نبذة','Color':'اللون','Something about you':'حاجة عنك','Connecting…':'بيتصل…','Reconnecting…':'بيعيد الاتصال…','Offline':'مفيش نت','You are banned':'أنت محظور','Today':'النهارده','Yesterday':'امبارح','Admin mode on':'وضع الأدمن شغال','Wrong password':'الباسورد غلط','Too many attempts, try later':'محاولات كتير، جرب بعدين','Slow down a little…':'على مهلك شوية…','That name is reserved, pick another':'الاسم ده محجوز، اختار غيره','Close':'قفل','I agree':'موافق','Chat':'الشات','Search':'بحث','Share':'مشاركة','Search members':'دور على عضو','Reported messages':'الرسائل المبلّغ عنها','👤 Profile':'👤 الملف الشخصي','↩ Reply':'↩ رد','🚩 Report':'🚩 بلّغ','⧉ Copy':'⧉ نسخ','Type at least 2 characters to search.':'اكتب حرفين على الأقل للبحث.','Searching messages…':'جارٍ البحث في الرسائل…','Searching loaded messages…':'جارٍ البحث في الرسائل المحمّلة…','No messages found.':'لم يتم العثور على رسائل.','Search is taking longer. Try again.':'البحث استغرق وقتًا أطول. حاول مرة أخرى.'};
const tr=k=>{const t=typeof zt==='function'?zt(k):k;return t===k&&document.documentElement.lang==='ar'&&AR[k]||t};
const arNodes=[];{const w=document.createTreeWalker($('main'),NodeFilter.SHOW_TEXT);while(w.nextNode()){const n=w.currentNode,k=n.nodeValue.trim();if(AR[k])arNodes.push([n,k])}}
document.addEventListener('zlang',()=>{for(const[n,k]of arNodes)n.nodeValue=tr(k);for(const e of document.querySelectorAll('#main [placeholder]')){e.dataset.ph=e.dataset.ph||e.getAttribute('placeholder');if(AR[e.dataset.ph])e.placeholder=tr(e.dataset.ph)}});
let slowSecs=0,lastSentAt=0,lastTap={id:0,t:0};
let editing=null,usersList=[],usersAt=0,wantUsers=false,divId=0;
let hasMore=false,loadingOlder=false,pinned=null,lockUntil=0,lockTimer=0,muteUntil=0,bridgeOn=false,repN=0,wantReports=false,mentionN=0;
const baseTitle=document.title;
const hhmm=ts=>new Date(ts).toLocaleTimeString([],{hour:'2-digit',minute:'2-digit'});
const esc=x=>x.replace(/[.*+?^${}()|[\]\\]/g,'\\$&');
const mentionsMe=t=>!!nick&&new RegExp('@'+esc(nick)+'(?![\\p{L}\\p{N}])','iu').test(t);
const colorOf=u=>{let h=0;for(const c of u)h=(h*31+c.charCodeAt(0))>>>0;return COLORS[h%COLORS.length]};
const nearBottom=()=>list.scrollHeight-list.scrollTop-list.clientHeight<90;
const markSeen=()=>{if(document.hidden)return;let m=0;for(const k of msgs.keys())if(k>m)m=k;if(m)store.set('zc_last',String(m))};
const toBottom=()=>{list.scrollTop=list.scrollHeight;unseen=0;down.hidden=true;mentQ.length=0;downM.hidden=true;markSeen()};
const fmtT=ts=>new Date(ts).toLocaleTimeString([],{hour:'2-digit',minute:'2-digit'});
const fmtD=ts=>{const d=new Date(ts),t=new Date(),y=new Date(Date.now()-864e5);return d.toDateString()===t.toDateString()?'Today':d.toDateString()===y.toDateString()?'Yesterday':d.toLocaleDateString([],{day:'numeric',month:'short',year:'numeric'})};
const el=(tag,cls,txt)=>{const e=document.createElement(tag);if(cls)e.className=cls;if(txt!=null)e.textContent=txt;return e};
// DOM row virtualization: off-screen message rows are replaced by measured placeholders.
// The original row (including its event handlers) is kept detached and restored on approach.
const virtualRows=new WeakMap();
const rowPlaceholders=new WeakMap();
const rowSync=typeof MutationObserver==='function'?new MutationObserver(records=>{
  for(const r of records){const real=virtualRows.get(r.target);if(real)real.className=r.target.className.replace(/\bz-vplaceholder\b/g,'').trim()}
}):null;
function restoreRow(placeholder){
  const real=virtualRows.get(placeholder);if(!real)return real;
  real.className=placeholder.className.replace(/\bz-vplaceholder\b/g,'').trim();
  placeholder.replaceWith(real);virtualRows.delete(placeholder);rowPlaceholders.delete(real);
  if(messageObserver)messageObserver.observe(real);
  return real;
}
function virtualizeRow(real){
  if(!real||!real.isConnected||rowPlaceholders.has(real))return;
  const rect=real.getBoundingClientRect(),h=Math.max(36,Math.ceil(rect.height));
  const ph=el('div','ch-m z-vplaceholder');ph.className=real.className+' z-vplaceholder';
  ph.dataset.id=real.dataset.id||'';if(real.dataset.uid)ph.dataset.uid=real.dataset.uid;
  ph.style.height=h+'px';ph.style.minHeight=h+'px';ph.style.boxSizing='border-box';
  ph.setAttribute('aria-label','Message temporarily outside the visible area');
  virtualRows.set(ph,real);rowPlaceholders.set(real,ph);real.replaceWith(ph);
  if(rowSync)rowSync.observe(ph,{attributes:true,attributeFilter:['class']});
  if(messageObserver)messageObserver.observe(ph);
}
// Search is off the critical path: create its Worker only when the visitor opens search.
let searchWorker=null,searchRequest=0,searchServerResponded=false;
function ensureSearchWorker(){
  if(searchWorker||!('Worker' in window))return searchWorker;
  try{
    searchWorker=new Worker('chat-search-worker.js?v=289');
    searchWorker.onmessage=e=>{const d=e.data||{};if(d.type!=='results'||d.requestId!==searchRequest||d.query!==sInp.value.trim()||searchServerResponded)return;const results=d.ids.map(id=>msgs.get(Number(id))||msgs.get(id)).filter(Boolean);if(results.length||!live())drawFound({q:d.query,msgs:results});};
    const seed=Array.from(msgs.values()).slice(-800);let at=0;
    const sendChunk=()=>{if(!searchWorker||at>=seed.length)return;const chunk=seed.slice(at,at+100);at+=chunk.length;searchWorker.postMessage({type:'seed',messages:chunk,append:at>chunk.length});if(at<seed.length)(window.requestIdleCallback||((fn)=>setTimeout(fn,30)))(sendChunk,{timeout:120});};
    sendChunk();
  }catch(_){searchWorker=null}
  return searchWorker;
}
function indexMessage(m){if(searchWorker)searchWorker.postMessage({type:'upsert',message:{id:m.id,text:m.text,nick:m.nick,ts:m.ts}})}
const messageObserver=typeof IntersectionObserver==='function'&&(!window.ZestFlags||window.ZestFlags.is('chatVirtualization'))?new IntersectionObserver(entries=>{
  for(const entry of entries){
    const node=entry.target;
    if(entry.isIntersecting){if(virtualRows.has(node))restoreRow(node)}
    else if(node.classList&&node.classList.contains('ch-m')&&!node.classList.contains('z-vplaceholder'))virtualizeRow(node);
  }
},{root:list,rootMargin:(window.ZestPerf&&window.ZestPerf.isLite()?'360px 0px':'620px 0px'),threshold:0}):null;
const watchMessage=w=>{if(messageObserver&&w&&w.classList&&w.classList.contains('ch-m'))messageObserver.observe(w)};
const messageContent=w=>virtualRows.get(w)||w;
const solved=new Set(),mentQ=[],downM=el('i','dm');downM.hidden=true;down.appendChild(downM);

// line icons for the header buttons (same style as the rest of the site); built with DOM methods, no innerHTML
const ICO={
  user:'<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>',
  search:'<circle cx="11" cy="11" r="7"/><path d="M21 21l-4.3-4.3"/>',
  info:'<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 7.5h.01"/>',
  bell:'<path d="M6 8a6 6 0 0 1 12 0c0 7 3 8 3 8H3s3-1 3-8"/><path d="M10.3 20a2 2 0 0 0 3.4 0"/>',
  bellOff:'<path d="M8.7 3A6 6 0 0 1 18 8c0 2.9.5 4.9 1.1 6.2M6.3 6.3C6.1 6.9 6 7.4 6 8c0 7-3 8-3 8h13"/><path d="M10.3 20a2 2 0 0 0 3.4 0M2 2l20 20"/>',
  at:'<circle cx="12" cy="12" r="4"/><path d="M16 8v5a3 3 0 0 0 6 0v-1a10 10 0 1 0-4 8"/>',
  flag:'<path d="M5 21V4M5 4h11l-2 4 2 4H5"/>',
  camera:'<path d="M4 8h3l2-3h6l2 3h3v11H4z"/><circle cx="12" cy="13" r="3.5"/>',
  gear:'<circle cx="12" cy="12" r="3"/><path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.2 2.2M16.2 16.2l2.2 2.2M5.6 18.4l2.2-2.2M16.2 7.8l2.2-2.2"/>',
  bubble:'<path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z"/>',
  users:'<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0M16 4.8a3.5 3.5 0 0 1 0 6.4M18 14.5a6.5 6.5 0 0 1 3.5 5.5"/>',
  edit:'<path d="M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4"/>'
};
const icon=n=>{
  const NS='http://www.w3.org/2000/svg',s=document.createElementNS(NS,'svg');
  s.setAttribute('viewBox','0 0 24 24');s.setAttribute('class','ci');s.setAttribute('aria-hidden','true');
  const g=document.createElementNS(NS,'g');
  new DOMParser().parseFromString('<svg xmlns="'+NS+'">'+ICO[n]+'</svg>','image/svg+xml').documentElement.childNodes.forEach(c=>g.appendChild(document.importNode(c,true)));
  s.appendChild(g);return s;
};

// v177: topic tags get a color (bug / idea / question / support, Arabic or English)
const TAGC={'باج':'bug','bug':'bug','اقتراح':'idea','idea':'idea','سؤال':'q','question':'q','دعم':'sup','support':'sup'};
// v176: #hashtags in plain text open the search box with that tag
function tagText(node,str){
  const re=/#[\p{L}_][\p{L}\p{N}_]{1,29}/gu;let last=0,m;
  while((m=re.exec(str))){
    if(m.index>last)node.appendChild(document.createTextNode(str.slice(last,m.index)));
    const tag=m[0],tc=TAGC[tag.slice(1).toLowerCase()],b=el('button','ch-ht'+(tc?' ch-t-'+tc:''),tag);b.type='button';
    b.onclick=e=>{e.stopPropagation();openSearch();sInp.value=tag;sInp.dispatchEvent(new Event('input',{bubbles:true}))};
    node.appendChild(b);last=m.index+m[0].length;
  }
  if(last<str.length)node.appendChild(document.createTextNode(str.slice(last)));
}
// links in messages become real links (http/https only; text is never parsed as HTML)
function linkify(node,text){
  const re=/https?:\/\/[^\s<>"']+/gi;let last=0,m;
  while((m=re.exec(text))){
    let u=m[0],tail='';const p=u.match(/[.,;:!?)\]]+$/);if(p){tail=p[0];u=u.slice(0,-tail.length)}
    if(m.index>last)tagText(node,text.slice(last,m.index));
    try{const x=new URL(u);if(!/^https?:$/.test(x.protocol))throw 0;const a=el('a',null,u);a.href=x.href;a.target='_blank';a.rel='noopener noreferrer nofollow ugc';node.appendChild(a)}catch(_){node.appendChild(document.createTextNode(u))}
    if(tail)node.appendChild(document.createTextNode(tail));
    last=m.index+m[0].length;
  }
  if(last<text.length)tagText(node,text.slice(last));
}
// **bold**, `code` and ```code blocks``` (everything else, including links, stays plain text)
function rich(node,text){
  const re=/```([\s\S]+?)```|`([^`\n]+)`|\*\*([^*\n]+)\*\*/g;let last=0,m;
  while((m=re.exec(text))){
    if(m.index>last)linkify(node,text.slice(last,m.index));
    if(m[1]!=null){const w=el('div','ch-cb'),p=el('pre',null,m[1].replace(/^\n/,'')),b=el('button',null,'⧉');p.dir='ltr';b.type='button';b.setAttribute('aria-label',L('نسخ الكود','Copy code'));b.onclick=e=>{e.stopPropagation();try{navigator.clipboard.writeText(p.textContent);b.textContent='✓';setTimeout(()=>{b.textContent='⧉'},1200)}catch(_){}};w.append(p,b);if(p.textContent.split('\n').length>8){w.classList.add('cl');const t=el('button','ch-cx',L('عرض الكل','Show all'));t.type='button';t.onclick=e=>{e.stopPropagation();const c=w.classList.toggle('cl');t.textContent=c?L('عرض الكل','Show all'):L('طي','Collapse')};w.appendChild(t)}node.appendChild(w)}
    else if(m[2]!=null){const k=el('code',null,m[2]);k.dir='ltr';node.appendChild(k)}
    else node.appendChild(el('b',null,m[3]));
    last=m.index+m[0].length;
  }
  if(last<text.length)linkify(node,text.slice(last));
}
// optional sound for new messages from other people (off by default, remembered on this phone)
let snd=store.get('zc_snd')==='1',actx;
const dndOn=()=>+store.get('zc_dnd')>Date.now();
// followed people (alert when they write), people muted on this device only, and the people I blocked (the server keeps that list)
const lsList=k=>{try{const a=JSON.parse(store.get(k)||'[]');return Array.isArray(a)?a:[]}catch(_){return[]}};
let followed=lsList('zc_follow').filter(f=>f&&typeof f.uid==='string'),muted=new Set(lsList('zc_mute').filter(x=>typeof x==='string')),blockedSet=new Set();
const isFollowed=u=>followed.some(f=>f.uid===u);
function toggleFollow(p){
  if(isFollowed(p.uid))followed=followed.filter(f=>f.uid!==p.uid);
  else{followed.push({uid:p.uid,nick:p.nick});followed=followed.slice(-100);try{if('Notification' in self&&Notification.permission==='default')Notification.requestPermission()}catch(_){}}
  store.set('zc_follow',JSON.stringify(followed));
}
function setMute(u,on){
  if(on)muted.add(u);else muted.delete(u);
  store.set('zc_mute',JSON.stringify([...muted].slice(0,300)));
  document.querySelectorAll('.ch-m[data-uid="'+CSS.escape(u)+'"]').forEach(w=>w.classList.toggle('muted',on));
}
let toastEl,toastT;
function toast(t){if(!toastEl){toastEl=el('div','ch-toast');toastEl.setAttribute('role','status');document.body.appendChild(toastEl)}toastEl.textContent=t;toastEl.classList.add('on');clearTimeout(toastT);toastT=setTimeout(()=>toastEl.classList.remove('on'),3500)}
// v179: alert words (for example a phone model): a message from someone else that contains one gets the same ping as a mention
function kwAlert(m){
  if(m.uid===myPid||muted.has(m.uid)||dndOn()||m.img||m.poll)return;
  const k=lsList('zc_kw').filter(x=>typeof x==='string'&&x);if(!k.length)return;
  const t=String(m.text||'').toLowerCase(),hit=k.find(w=>t.includes(w));if(!hit)return;
  pingMention(m.id);if(!document.hidden)toast('🔔 '+hit+' · '+m.nick);
}
function followAlert(m){
  if(m.uid===myPid||muted.has(m.uid)||!isFollowed(m.uid)||dndOn())return;
  const body=String(m.text||'').slice(0,80);
  if(document.hidden){try{if('Notification' in self&&Notification.permission==='granted')new Notification(m.nick,{body,tag:'zf-'+m.uid})}catch(_){}}
  else toast('🔔 '+m.nick+': '+body);
}
function beep(m){
  if(!snd||dndOn()||m.uid===myPid||muted.has(m.uid))return;
  try{actx=actx||new(self.AudioContext||self.webkitAudioContext)();const o=actx.createOscillator(),g=actx.createGain();
    o.frequency.value=880;g.gain.value=.05;o.connect(g);g.connect(actx.destination);o.start();o.stop(actx.currentTime+.12)}catch(_){}
}
// header: tapping the group name opens the chat menu (profile, members, search, sound, rules, group settings, reports)
const moreBtn=$('chatMenu'),menuLabels=[];
let morePop,soundMi,descMi,pollMi,staffMi=[],ownerMi=[],isMod=false,approveOn=false,pinAt=0;
function more(){
  if(morePop)return morePop;
  morePop=el('div','ch-mp');morePop.hidden=true;morePop.setAttribute('role','menu');
  moreBtn.closest('.wrap').appendChild(morePop);
  const close=()=>{morePop.hidden=true;moreBtn.setAttribute('aria-expanded','false')};
  moreBtn.onclick=e=>{e.stopPropagation();const o=morePop.hidden;if(o)drawMenu();morePop.hidden=!o;moreBtn.setAttribute('aria-expanded',String(o))};
  document.addEventListener('click',e=>{if(!morePop.hidden&&!morePop.contains(e.target))close()});
  document.addEventListener('keydown',e=>{if(e.key==='Escape'&&!morePop.hidden){close();moreBtn.focus()}});
  morePop.addEventListener('click',e=>{if(e.target.closest('.ch-mi'))close()}); // picking an item closes the menu
  return morePop;
}
function menuItem(ic,label,f){
  const x=el('button','ch-mi'),s=el('span','',tr(label));x.type='button';x.setAttribute('role','menuitem');x.append(icon(ic),s);x.onclick=f;
  menuLabels.push([s,label]);more().appendChild(x);return x;
}
// labels are refreshed on every opening: the dictionary loads after this script
function drawMenu(){
  for(const[s,k]of menuLabels)s.textContent=tr(k);
  soundMi.firstChild.replaceWith(icon(snd?'bell':'bellOff'));soundMi.setAttribute('aria-pressed',String(snd));
  soundMi.querySelector('.ch-v').textContent=tr(snd?'On':'Off');
  pollMi.hidden=!isAdmin;staffMi.forEach(x=>x.hidden=!(isAdmin||isMod));ownerMi.forEach(x=>x.hidden=!isAdmin);const d=(groupInfo&&groupInfo.desc)||'';descMi.textContent=d;descMi.hidden=!d;
}
(function(){
  descMi=el('p','ch-desc');descMi.dir='auto';descMi.hidden=true;more().appendChild(descMi);
  menuItem('user','My profile',()=>{if(nick&&myPid)openPage(myPid);else askName()});
  menuItem('users','Members',()=>openMembers());
  menuItem('search','Search messages',openSearch);
  soundMi=menuItem('bell','Message sound',()=>{snd=!snd;store.set('zc_snd',snd?'1':'0')});soundMi.appendChild(el('small','ch-v'));
  if(self.Notification&&Notification.permission==='default')menuItem('at','Alert me when someone mentions me',function(){Notification.requestPermission().then(p=>{if(p!=='default')this.hidden=true})});
  menuItem('info','Chat rules',()=>rulesDlg.showModal());
  menuItem('camera','إرسال صورة · Send photo',()=>{if(!live())return sys(L('مفيش اتصال','Not connected'));if(store.get('zc_rules')!==RULES_V)return rulesDlg.showModal();chatFile.value='';chatFile.click()});
  menuItem('flag','المحفوظات · Saved messages',()=>openSaved());
  pollMi=menuItem('flag','استطلاع جديد · New poll',()=>newPoll());pollMi.hidden=true;
  const ask=o=>()=>{if(live())ws.send(JSON.stringify(o));else sys(L('مفيش اتصال','Not connected'))};
  menuItem('bell','تسجيل صوتي · Voice message',()=>record());
  menuItem('users','أنشط الأعضاء · Top members',ask({t:'top'}));
  menuItem('info','مشاكل وحلول · Solutions',ask({t:'sols'}));
  staffMi=[menuItem('flag','مراجعة المعلّق · Review pending',ask({t:'pend'}))];
  ownerMi=[menuItem('gear','موافقة على الصور · Photo approval',ask({t:'approve'})),menuItem('bell','إعلان مجدول · Schedule announcement',()=>{const text=prompt(L('نص الإعلان','Announcement text'));if(!text)return;const mins=parseInt(prompt(L('ينزل بعد كام دقيقة؟','Post after how many minutes?'),'60'),10);if(mins>0&&live())ws.send(JSON.stringify({t:'schedule',text,mins}))})];
  menuItem('bellOff','ما تزعجنيش ساعة · Do not disturb 1h',()=>{if(dndOn()){store.set('zc_dnd','0');sys(L('رجّعت الصوت والتنبيهات','Sound and alerts are back'))}else{store.set('zc_dnd',String(Date.now()+36e5));sys('🌙 '+L('مفيش صوت ولا تنبيهات لمدة ساعة','No sound or alerts for one hour'))}});
  menuItem('edit','Edit group',()=>editGroup());
  menuItem('edit','حجم الخط · Font size',()=>{fsI=(fsI+1)%FS.length;store.set('zc_fs',String(fsI));applyFs();toast(L('حجم الخط: ','Font size: ')+['100%','112%','125%'][fsI])});
  menuItem('flag','تصدير المحفوظات · Export saved',()=>{const a=savedGet();if(!a.length)return toast(L('مفيش رسائل محفوظة','Nothing saved yet'));const txt=a.map(x=>x.nick+' ('+new Date(x.ts).toLocaleString()+'):\n'+x.text).join('\n\n---\n\n');const u=URL.createObjectURL(new Blob([txt],{type:'text/plain;charset=utf-8'})),l=el('a');l.href=u;l.download='zest-saved.txt';document.body.appendChild(l);l.click();l.remove();setTimeout(()=>URL.revokeObjectURL(u),4000)});
  menuItem('gear','تقليل الحركة · Reduce motion',()=>{rmOn=!rmOn;store.set('zc_rm',rmOn?'1':'0');applyRm();toast(rmOn?L('الحركة اتقلّلت','Motion reduced'):L('الحركة رجعت','Motion restored'))});
  menuItem('search','روابط الشات · Shared links',()=>{const seen=new Set(),out=[];for(const m of [...msgs.values()].sort((a,b)=>b.ts-a.ts)){for(const u of String(m.text||'').match(/https?:\/\/[^\s<>"']+/gi)||[]){if(!seen.has(u)){seen.add(u);out.push([m,u])}}}
    openBox('🔗 '+L('الروابط المشاركة','Shared links'),out.length?'':L('مفيش روابط في الرسائل المحمّلة','No links in the loaded messages'));
    for(const[m,u]of out.slice(0,60)){const r=row(m.nick+' · '+new Date(m.ts).toLocaleDateString(),u);r.append(pbtn('pf-btn',null,L('فتح','Open'),()=>{try{const x=new URL(u);if(/^https?:$/.test(x.protocol)&&confirm(L('هتفتح رابط خارجي:\n','Open external link:\n')+x.host))window.open(x.href,'_blank','noopener,noreferrer')}catch(_){}}))}});
  menuItem('camera','معرض الصور · Photo gallery',()=>{const ph=[...msgs.values()].filter(m=>m.img===1).sort((a,b)=>b.ts-a.ts).slice(0,60);openBox('🖼️ '+L('الصور','Photos'),ph.length?'':L('مفيش صور في الرسائل المحمّلة','No photos in the loaded messages'));
    if(ph.length){const g=el('div','ch-gal');for(const m of ph)g.appendChild(photo(m.id));box.querySelector('.ch-found').appendChild(g)}});
  menuItem('at','منشن · Mention someone',()=>{inp.focus();const v=inp.value,pre=v&&!/\s$/.test(v)?' ':'';inp.value=v+pre+'@';resize();inp.dispatchEvent(new Event('input'))});
  menuItem('flag','المواضيع · Topics',()=>{
    openBox('🏷️ '+L('المواضيع','Topics'),'');const f=box.querySelector('.ch-found');
    const T=[['🐞',L('باج','Bug'),'#باج'],['💡',L('اقتراح','Idea'),'#اقتراح'],['❓',L('سؤال','Question'),'#سؤال'],['📱',L('دعم جهاز','Device support'),'#دعم']];
    f.appendChild(el('p','muted',L('ابدأ رسالتك بتاج:','Start a message with a tag:')));
    for(const[ic,name,tag]of T)f.appendChild(pbtn('pf-btn',null,ic+' '+name,()=>{box.close();const v=inp.value.replace(/^#[\p{L}_]+\s*/u,'');inp.value=tag+' '+v;resize();inp.dispatchEvent(new Event('input'));inp.focus()}));
    f.appendChild(pbtn('pf-btn',null,'🐞 '+L('قالب بلاغ باج','Bug report template'),()=>{box.close();const a=L('الجهاز: ','Device: '),h='#باج\n'+a;inp.value=h+'\n'+L('نسخة الروم: ','ROM version: ')+'\n'+L('المشكلة: ','Problem: ')+'\n'+L('الخطوات: ','Steps: ');resize();inp.dispatchEvent(new Event('input'));inp.focus();inp.setSelectionRange(h.length,h.length)}));
    f.appendChild(el('p','muted',L('تصفح حسب التاج:','Browse by tag:')));
    for(const[ic,name,tag]of T)f.appendChild(pbtn('pf-btn',null,ic+' '+tag,()=>{box.close();openSearch();sInp.value=tag;sInp.dispatchEvent(new Event('input',{bubbles:true}))}));
  });
  menuItem('bell','كلمات تنبيه · Alert words',()=>{const cur=lsList('zc_kw').filter(x=>typeof x==='string').join(', ');const v=prompt(L('كلمات تنبّهك لما حد يكتبها (بينها فاصلة، فاضي = مسح)','Words that alert you when someone writes them (comma separated, empty = clear)'),cur);if(v===null)return;const a=[...new Set(v.split(/[,،]/).map(x=>x.trim().toLowerCase()).filter(x=>x.length>=2&&x.length<=30))].slice(0,10);store.set('zc_kw',JSON.stringify(a));toast(a.length?L('هنبّهك على: ','Alerting on: ')+a.join(', '):L('اتمسحت كلمات التنبيه','Alert words cleared'))});
  menuItem('info','وضع القراءة · Reading mode',()=>{rdOn=!rdOn;store.set('zc_rd',rdOn?'1':'0');applyRd();toast(rdOn?L('وضع القراءة شغال (القايمة فيها نفس الزر لإيقافه)','Reading mode is on (use the same menu item to turn it off)'):L('وضع القراءة اتقفل','Reading mode is off'))});
  // v170: sections (Me / Chat / Admin); photo + voice moved to the attach and mic buttons
  const by=k=>{const e=menuLabels.find(x=>x[1]===k);return e&&e[0].parentElement};
  const head=(ar,en,staff)=>{const h=el('div','ch-mh',L(ar,en));more().appendChild(h);if(staff)staffMi.push(h)};
  const put=(...ks)=>{for(const k of ks){const x=by(k);if(x)more().appendChild(x)}};
  more().appendChild(descMi);
  head('أنا','Me');put('My profile','حجم الخط · Font size','كلمات تنبيه · Alert words','وضع القراءة · Reading mode','تقليل الحركة · Reduce motion','تصدير المحفوظات · Export saved','ما تزعجنيش ساعة · Do not disturb 1h','الثيمات · Themes','المحفوظات · Saved messages','Message sound','Alert me when someone mentions me');
  head('الشات','Chat');put('Members','المواضيع · Topics','روابط الشات · Shared links','معرض الصور · Photo gallery','منشن · Mention someone','Search messages','أنشط الأعضاء · Top members','مشاكل وحلول · Solutions','Chat rules','Edit group');
  head('الإدارة','Admin',true);put('استطلاع جديد · New poll','مراجعة المعلّق · Review pending','موافقة على الصور · Photo approval','إعلان مجدول · Schedule announcement');
  for(const k of ['إرسال صورة · Send photo','تسجيل صوتي · Voice message']){const x=by(k);if(x)x.hidden=true}
})();
// avatar: the photo, or the first letter on the person's color
function paint(a,p){
  a.textContent='';a.style.background=p.color||colorOf(p.uid||'');
  if(p.av){const i=el('img');i.src=p.av;i.alt='';a.appendChild(i)}else a.textContent=Array.from(p.nick||'?')[0].toUpperCase();
}
function avatar(m){
  const a=el('button','pf-av');a.type='button';a.dataset.uid=m.uid;a.setAttribute('aria-label','Profile of '+m.nick);
  paint(a,profs.get(m.uid)||m);
  if(!profs.has(m.uid)&&!asked.has(m.uid)){asked.add(m.uid);while(asked.size>500)asked.delete(asked.values().next().value);who(m.uid)}
  return a;
}
const live=()=>ws&&ws.readyState===1;
function who(u){if(live())ws.send(JSON.stringify({t:'who',uid:u}))}
function gotProfile(p){
  profs.delete(p.uid);profs.set(p.uid,p);while(profs.size>300)profs.delete(profs.keys().next().value);
  for(const w of list.querySelectorAll('.ch-m')){const a=messageContent(w).querySelector('.pf-av[data-uid="'+CSS.escape(p.uid)+'"]');if(a)paint(a,p)}
  if(cardUid===p.uid&&card.open)drawCard(p);
}
const imgCache=new Map();const imgWant=new Set();const imgLoading=new Set();let imgTimer=0;
// Under browser memory pressure, release disposable in-memory media/search state; durable IndexedDB media stays intact.
addEventListener('zmemorypressure',()=>{clearTimeout(imgTimer);imgTimer=0;imgCache.clear();imgWant.clear();imgLoading.clear();typers.clear();drawTyping();while(profs.size>100)profs.delete(profs.keys().next().value);while(solved.size>500)solved.delete(solved.values().next().value);if(searchWorker){searchWorker.terminate();searchWorker=null;searchRequest++}});
function cacheImage(id,url){imgCache.delete(id);imgCache.set(id,url);while(imgCache.size>24)imgCache.delete(imgCache.keys().next().value);if(window.ZestChatCache)ZestChatCache.put(id,url).catch(()=>{})}
function hydrateMedia(id,node){if(imgCache.has(id)){node.src=imgCache.get(id);return}if(window.ZestChatCache&&!imgLoading.has(id)){imgLoading.add(id);ZestChatCache.get(id).then(url=>{if(url&&node.isConnected&&!node.getAttribute('src')){cacheImage(id,url);node.src=url}else if(!url)queueImage(id)}).catch(()=>queueImage(id)).finally(()=>imgLoading.delete(id));return}queueImage(id)}
function queueImage(id){if(!imgCache.has(id))imgWant.add(id);clearTimeout(imgTimer);imgTimer=setTimeout(askImgs,60)}
function photo(id){const i=el('img','ch-img');i.dataset.img=id;i.alt='📷';i.loading='lazy';i.decoding='async';try{i.fetchPriority='low'}catch(_){}if(imgCache.has(id))i.src=imgCache.get(id);else hydrateMedia(id,i);i.onclick=e=>{e.stopPropagation();if(i.src)view(i.src,(msgs.get(id)||{}).text)};return i}
function askImgs(){if(!live()||!imgWant.size)return;const net=navigator.connection||{},batch=net.saveData||net.effectiveType==='2g'?6:net.effectiveType==='3g'?10:20;const ids=Array.from(imgWant).slice(0,batch);for(const id of ids)imgWant.delete(id);try{ws.send(JSON.stringify({t:'imgs',ids}))}catch(_){for(const id of ids)imgWant.add(id)}if(imgWant.size)imgTimer=setTimeout(askImgs,700)}
function voice(id){const a=el('audio','ch-aud');a.controls=true;a.preload='none';a.dataset.img=id;if(imgCache.has(id))a.src=imgCache.get(id);else hydrateMedia(id,a);a.onclick=e=>e.stopPropagation();const w=el('span','ch-vw'),sp=el('button','ch-sp','1×'),R=[1,1.5,2];let ri=0;sp.type='button';sp.setAttribute('aria-label',L('سرعة التشغيل','Playback speed'));sp.onclick=e=>{e.stopPropagation();ri=(ri+1)%R.length;a.playbackRate=R[ri];sp.textContent=R[ri]+'×'};a.addEventListener('play',()=>{a.playbackRate=R[ri]});w.append(a,sp);return w}
function drawPoll(box,m){box.textContent='';const v=m.poll.v||{},total=Object.values(v).reduce((a,b)=>a+b.length,0);m.poll.opts.forEach((o,i)=>{const n=(v[i]||[]).length,pc=total?Math.round(n*100/total):0,b=el('button',(v[i]||[]).includes(myPid)?'on':'');b.type='button';b.style.setProperty('--p',pc+'%');b.append(el('span','',o),el('small','',pc+'% · '+n));b.onclick=e=>{e.stopPropagation();if(live())ws.send(JSON.stringify({t:'vote',id:m.id,i}))};box.appendChild(b)})}
// themes: background + hue/saturation of the whole chat + my bubble color. Index order = the old backgrounds (a saved choice keeps working)
const THEMES=[{n:['الافتراضي','Default'],bg:'',hs:0,ss:1,a:''}]; // blue only
const bg=0;
function pageTheme(){const d=document.querySelector('.ch-mem.pg');if(!d)return;const t=THEMES[bg];d.style.background=t.bg||'';if(t.a)d.style.setProperty('--a',t.a);else d.style.removeProperty('--a')}
function drawBg(){const t=THEMES[bg],r=document.documentElement.style,ch=$('chat').style;ch.background=t.bg;r.setProperty('--hs',String(t.hs));r.setProperty('--ss',String(t.ss));if(t.a)ch.setProperty('--a',t.a);else ch.removeProperty('--a');pageTheme()}
function welcome(){if(store.get('zc_hi'))return;store.set('zc_hi','1');const g=groupInfo;
  setTimeout(()=>{const k=el('div','ch-wc');for(const[h,t]of[['install.html',L('📘 التثبيت','📘 Install')],['supported.html',L('📱 الأجهزة المدعومة','📱 Supported phones')],['download.html',L('⬇️ التحميل','⬇️ Download')]]){const a=el('a',null,t);a.href=h;k.appendChild(a)}list.appendChild(k);lastUid=null},80);
 setTimeout(()=>sys('👋 '+L('أهلًا ','Welcome ')+nick+L(' في ',' to ')+((g&&g.name)||'ZesT community')+(g&&g.desc?' · '+g.desc:'')),50)}
function sys(t){t=tr(t);const e=el('div','ch-sys',t);list.appendChild(e);lastUid=null}
function add(m,quiet,target){
  const host=target||list,stick=nearBottom()||m.uid===myPid;
  const day=fmtD(m.ts);if(day!==lastDay){host.appendChild(el('div','ch-day',tr(day)));lastDay=day;lastUid=null}
  if(divId&&m.id===divId){const nd=el('div','ch-new',tr('New messages'));nd.id='newDiv';host.appendChild(nd);lastUid=null}
  const mine=m.uid===myPid,cont=lastUid===m.uid;lastUid=m.uid;
  const w=el('div','ch-m'+(mine?' me':'')+(cont?' cont':''));w.dataset.id=m.id;w.dataset.uid=m.uid;if(!mine&&muted.has(m.uid))w.classList.add('muted');
  const b=el('div','ch-b');
  if(!mine){w.classList.add('has-av');if(!cont)w.appendChild(avatar(m))}
  if(!mine&&!cont){const n=el('div','ch-n');const s=el('span','pf-name',m.nick);s.dataset.uid=m.uid;s.style.color=m.color||colorOf(m.uid);n.appendChild(s);if(m.admin)n.appendChild(el('span','ch-badge','ADMIN'));else if(m.helper)n.appendChild(el('span','ch-badge ch-hbadge','🛡️ '+L('مساعد','Helper')));b.appendChild(n)}
  if(m.reply){const q=el('div','ch-q');q.appendChild(el('b',null,m.reply.nick));q.appendChild(el('span',null,m.reply.text));q.dataset.go=m.reply.id;q.dir='auto';b.appendChild(q)}
  const t=el('span','ch-tx');t.dir='auto';if(!(m.img&&(m.text==='📷'||m.text==='🎤')))rich(t,m.text);if(m.img)b.appendChild(m.img===2?voice(m.id):photo(m.id));b.appendChild(t);if(m.poll){const p=el('div','ch-poll');drawPoll(p,m);b.appendChild(p)}if(m.edited)b.appendChild(el('span','ch-ed',tr('edited')));b.appendChild(el('span','ch-t',fmtT(m.ts)));
  if(!mine&&mentionsMe(m.text))w.classList.add('mentioned');
  if(!m.img&&!m.poll&&STK_RE.test(String(m.text).trim()))w.classList.add('stk');
  w.appendChild(b);const rb=el('div','ch-rx');w.appendChild(rb);host.appendChild(w);msgs.set(m.id,m);if(searchWorker)indexMessage(m);if(!target){drawReacts(m.id,m.r||{});if(solved.has(m.id))markSolved(m.id);watchMessage(w)}
  if(quiet||w.classList.contains('muted'))return w;
  if(stick)toBottom();else{unseen++;downN.textContent=unseen;down.hidden=false}
  return w;
}
function addBatch(items,clear=false){
  if(clear){if(messageObserver)list.querySelectorAll('.ch-m').forEach(w=>messageObserver.unobserve(w));if(rowSync)rowSync.disconnect();list.textContent='';msgs.clear();if(searchWorker)searchWorker.postMessage({type:'clear'});lastDay='';lastUid=null}
  const fragment=document.createDocumentFragment(),added=[];
  // Keep the node returned by add(): avoid one full-list querySelector per message.
  for(const m of items){const w=add(m,true,fragment);if(w)added.push([m,w])}
  list.appendChild(fragment);
  for(const [m,w] of added){drawReacts(m.id,m.r||{},w);if(solved.has(m.id))markSolved(m.id);watchMessage(w)}
}
function drawReacts(id,r,node){
  const w=node||list.querySelector('[data-id="'+CSS.escape(String(id))+'"]');if(!w)return;const root=messageContent(w),rb=root.querySelector('.ch-rx');if(!rb)return;rb.textContent='';
  for(const e of Object.keys(r)){const u=r[e];if(!u.length)continue;
    const c=el('button','ch-rc'+(u.includes(myPid)?' mine':''));c.type='button';c.setAttribute('aria-label',e+' ×'+u.length);c.setAttribute('aria-pressed',String(u.includes(myPid)));c.dataset.e=e;c.dataset.id=id;
    c.appendChild(el('span',null,e));c.appendChild(el('span','n',String(u.length)));rb.appendChild(c)}
}
function setStatus(t,on){status.textContent=tr(t);status.className=on?'on':''}

let pageLeaving=false;
function connect(){
  if(pageLeaving||banned||!nick)return;
  setStatus('Connecting…');
  ws=new WebSocket(WS_URL);
  ws.onopen=()=>{retry=0;ws.send(JSON.stringify({t:'join',uid,nick,color}));if(imgWant.size)askImgs();if(onDlg.open)setTimeout(()=>{memOff=0;loadMembers()},400);sess.del('zc_pw');const token=sessionStorage.getItem('zadm');if(token)ws.send(JSON.stringify({t:'auth',token}))};
  ws.onmessage=e=>{let d;try{d=JSON.parse(e.data)}catch(_){return}
    if(d.t==='hist'){myPid=(d.me&&d.me.uid)||'';profs.clear();asked.clear();for(const p of Object.values(d.profiles||{}))profs.set(p.uid,p);{const ls=+store.get('zc_last')||0;divId=0;if(ls)for(const m of d.msgs)if(m.id>ls&&m.uid!==myPid){divId=m.id;break}}addBatch(d.msgs||[],true);isMod=!!d.mod;approveOn=!!d.approve;welcome();if(!goHash()){const nd=$('newDiv');if(nd){nd.scrollIntoView({block:'start'});unseen=d.msgs.filter(m=>m.id>=divId&&m.uid!==myPid).length;downN.textContent=unseen;down.hidden=!unseen}else toBottom()}hasMore=!!d.more;drawPin(d.pin||null);drawGroup(d.group||null);setLock(d.lock||0);bridgeOn=!!d.bridge;send.disabled=!inp.value.trim()||isLocked()}
    else if(d.t==='older'){gotOlder(d)}
    else if(d.t==='edit'){const rm=msgs.get(d.id);if(rm){rm.text=d.text;rm.edited=1;indexMessage(rm)}const w=list.querySelector('[data-id="'+CSS.escape(String(d.id))+'"]');if(w){const root=messageContent(w),tx=root.querySelector('.ch-tx');if(tx){tx.textContent='';rich(tx,d.text)}if(!root.querySelector('.ch-ed'))root.querySelector('.ch-b').insertBefore(el('span','ch-ed',tr('edited')),root.querySelector('.ch-t'))}}
    else if(d.t==='users'){usersList=d.list||[];usersAt=Date.now();drawAc()}
    else if(d.t==='members')gotMembers(d)
    else if(d.t==='profs'){for(const p of d.list||[])gotProfile(p)}
    else if(d.t==='slow'){const was=slowSecs;slowSecs=d.secs|0;if(slowSecs!==was)sys(slowSecs?'🐢 '+L('الشات في الوضع البطيء: رسالة كل '+slowSecs+' ثانية','Slow mode: one message every '+slowSecs+' s'):'🐢 '+L('الوضع البطيء اتقفل','Slow mode is off'))}
    else if(d.t==='blocks'){blockedSet=new Set(d.list||[]);if(card.open)drawCard(profs.get(cardUid)||{uid:cardUid,nick:'…'});if(meDlg.open&&pageUid!==myPid)drawPage()}
    else if(d.t==='helper'){const p=profs.get(d.uid);if(p){p.helper=!!d.on;gotProfile(p)}for(const x of msgs.values())if(x.uid===d.uid)x.helper=!!d.on;for(const w of list.querySelectorAll('.ch-m[data-uid="'+CSS.escape(d.uid)+'"]')){const n=messageContent(w).querySelector('.ch-n');if(!n)continue;const b=n.querySelector('.ch-hbadge');if(d.on&&!b&&!n.querySelector('.ch-badge'))n.appendChild(el('span','ch-badge ch-hbadge','🛡️ '+L('مساعد','Helper')));else if(!d.on&&b)b.remove()}}
    else if(d.t==='err'&&d.e==='block_full')sys(L('وصلت الحد الأقصى للمحظورين (100)','Block list is full (100)'))
    else if(d.t==='tr')gotTr(d)
    else if(d.t==='srated'){rated.set(d.id,d.ok?1:0);markSolved(d.id)}
    else if(d.t==='solved'){if(d.rated){rated.clear();for(const k of Object.keys(d.rated))rated.set(+k,d.rated[k])}if(d.list){solved.clear();for(const i of d.list)solved.add(i);for(const i of d.list)markSolved(i)}else{if(d.on)solved.add(d.id);else solved.delete(d.id);markSolved(d.id)}}
    else if(d.t==='err'&&(d.e==='tr_fail'||d.e==='tr_slow'))sys(d.e==='tr_slow'?L('استنى شوية قبل ترجمة تانية','Wait a bit before translating again'):L('الترجمة مش متاحة دلوقتي','Translation is not available right now'))
    else if(d.t==='err'&&d.e==='slowmode')sys('🐢 '+L('الوضع البطيء شغال، استنى '+Math.ceil((d.wait||1000)/1000)+' ثانية','Slow mode is on, wait '+Math.ceil((d.wait||1000)/1000)+' s'))
    else if(d.t==='err'&&d.e==='too_late')sys(tr('It is too late to change this message.'))
    else if(d.t==='found'){if(d.q===sInp.value.trim())searchServerResponded=true;drawFound(d)}
    else if(d.t==='pin'){pinAt=0;drawPin(d.p)}
    else if(d.t==='role'){isMod=d.mod;sys(d.mod?L('بقيت مشرف','You are now a moderator'):L('مابقتش مشرف','You are no longer a moderator'))}
    else if(d.t==='approve'){approveOn=d.on;sys(d.on?L('الصور والصوت بقوا محتاجين موافقة','Photos and voice now need approval'):L('الموافقة اتلغت','Approval is off'))}
    else if(d.t==='held')sys(L('اتبعت للمشرفين، هيظهر بعد الموافقة','Sent to the moderators for approval'))
    else if(d.t==='pendn')sys(L('فيه حاجة مستنية موافقتك','Something is waiting for approval'))
    else if(d.t==='pendlist')openBox(L('مستني الموافقة','Waiting for approval'),d.n?'':L('مفيش حاجة','Nothing waiting'))
    else if(d.t==='penditem')pendItem(d)
    else if(d.t==='top'){openBox('🏆 '+L('أنشط الأعضاء','Top members'),d.list.length?'':L('لسه مفيش','Nothing yet'));d.list.forEach((u,i)=>row((['🥇','🥈','🥉'][i]||(i+1)+'.')+' '+u.nick,u.count+' '+L('رسالة','messages')+' · '+rankOf(u)[0]));
      {const hh=row('🛠️ '+L('أعلى حلّالين الأسبوع','Top solvers this week'),d.week&&d.week.length?'':L('لسه مفيش حلول الأسبوع ده','No solutions this week yet'));hh.classList.add('ch-hd');for(const[i,u]of(d.week||[]).entries())row((['🥇','🥈','🥉'][i]||(i+1)+'.')+' '+u.nick,u.n+' ✅ '+L('حل','solved'))}}
    else if(d.t==='sols'){openBox('🛠️ '+L('مشاكل وحلول','Problems and solutions'),d.list.length?'':L('لسه مفيش حلول','No solutions yet'));for(const x of d.list){const r=row(x.q?'❓ '+x.q:'💡 '+x.nick,'✅ '+x.a);if(isAdmin||isMod)r.append(pbtn('pf-btn dg',null,L('مسح','Delete'),()=>ws.send(JSON.stringify({t:'soldel',id:x.id}))))}}
    else if(d.t==='err'&&d.e==='pend_full')sys(L('عندك حاجات كتير مستنية موافقة','Too many items are waiting'))
    else if(d.t==='lock'){setLock(d.until);sys(d.until?tr('The admins locked the chat until')+' '+hhmm(d.until):tr('The chat is open again'))}
    else if(d.t==='muted'){muteUntil=d.until||0;if(muteUntil)sys(tr('You are muted until')+' '+hhmm(muteUntil))}
    else if(d.t==='reported')sys(tr('Thanks, the admins will take a look.'))
    else if(d.t==='reports')gotReports(d)
    else if(d.t==='filter')sys(tr('Blocked words')+': '+(d.words.join(', ')||'-')+' · '+tr('Links')+': '+(d.links?tr('allowed'):tr('blocked')))
    else if(d.t==='bridge'){bridgeOn=d.on;sys(d.on?tr('Telegram bridge is on'):tr('Telegram bridge is off'))}
    else if(d.t==='ok')sys(d.e==='kicked'?tr('Removed from the chat for now'):d.e==='muted'?tr('Muted'):d.e==='warned'?L('اتبعت التحذير ('+(d.n||1)+'/3)','Warning sent ('+(d.n||1)+'/3)'):tr('Unmuted'))
    else if(d.t==='warned')sys('⚠️ '+L('تحذير من الإدارة ('+d.n+'/'+d.max+'). '+(d.until?'اتكتمت ساعة.':'عند '+d.max+' تحذيرات هتتكتم.'),'Warning from the moderators ('+d.n+'/'+d.max+'). '+(d.until?'You are muted for one hour.':'At '+d.max+' warnings you get muted.')))
    else if(d.t==='err'&&d.e==='dupe')sys(L('نفس الرسالة اتكررت كتير، استنى شوية','You already sent that message, wait a little'))
    else if(d.t==='note')sys(d.text)
    else if(d.t==='group'){drawGroup(d.g);if(gSaving){clearTimeout(gSaving);gSaving=0;gDlg.close()}}
    else if(d.t==='err'&&(d.e==='bad_name'||d.e==='bad_photo')&&gDlg.open)groupError(d.e==='bad_name'?'That name can not be used':'This photo could not be used')
    else if(d.t==='err'&&(d.e==='bad_name'||d.e==='bad_photo')&&isAdmin&&!edit.open)sys(d.e==='bad_name'?tr('That name can not be used'):tr('This photo could not be used'))
    else if(d.t==='kicked'){banned=true;clearTimeout(kickTimer);setStatus(tr('You were removed from the chat for now'));inp.disabled=true;send.disabled=true;if(d.until)kickTimer=setTimeout(()=>{banned=false;inp.disabled=false;retry=0;connect()},Math.max(1000,d.until-Date.now())+500)}
    else if(d.t==='mention')pingMention(d.id)
    else if(d.t==='prof')gotProfile(d.p);
    else if(d.t==='ppage')gotPage(d);
    else if(d.t==='img'){cacheImage(d.id,d.img);imgLoading.delete(String(d.id));list.querySelectorAll('audio[data-img="'+d.id+'"]').forEach(a=>{a.src=d.img});list.querySelectorAll('img[data-img="'+d.id+'"]').forEach(i=>{const s=nearBottom();i.onload=()=>{if(s)toBottom()};i.src=d.img})}
    else if(d.t==='poll'){const rm=msgs.get(d.id);if(rm&&rm.poll){rm.poll.v=d.v;const w=list.querySelector('[data-id="'+d.id+'"]'),p=w&&messageContent(w).querySelector('.ch-poll');if(p)drawPoll(p,rm)}}
    else if(d.t==='pisaved'){if(pending)ws.send(JSON.stringify(pending.msg))}
    else if(d.t==='err'&&PERR[d.e]){const t=L(...PERR[d.e]);if(edit.open){$('eSave').disabled=false;$('eErr').textContent=t}else pageNote(t);if(d.e==='impersonate'&&!edit.open&&!meDlg.open)askName()}
    else if(d.t==='err'&&meDlg.open&&['locked','muted','filtered','nolinks','bad_photo'].includes(d.e))pageNote(L('ماينفعش دلوقتي','Not allowed right now'))
    else if(d.t==='saved'){if(pending){nick=pending.nick;color=pending.color;store.set('zc_nick',nick);store.set('zc_color',color)}edit.close();if(meDlg.open)setTimeout(()=>askPage(pageUid),800)}
    else if(d.t==='err'&&edit.open){$('eSave').disabled=false;$('eErr').textContent=d.e==='reserved'?'That name is reserved, pick another':d.e==='slow'?'Too many changes, try again in a few minutes':d.e==='bad_photo'?'This photo could not be used':'Please enter a name'}
    else if(d.t==='msg'){add(d.m);beep(d.m);followAlert(d.m);kwAlert(d.m);typers.delete(d.m.uid);drawTyping()}
    else if(d.t==='react'){const stick=nearBottom();const rm=msgs.get(d.id);if(rm)rm.r=d.r;drawReacts(d.id,d.r);if(stick)toBottom()}
    else if(d.t==='online')setStatus(d.n+' online',true);
    else if(d.t==='typing'){typers.set(d.uid,{n:d.nick,t:Date.now()});drawTyping()}
    else if(d.t==='del'){const w=list.querySelector('[data-id="'+CSS.escape(String(d.id))+'"]'),x=w&&messageContent(w).querySelector('.ch-b');if(x){x.textContent='🚫 Message deleted';x.style.opacity='.6'}msgs.delete(d.id);if(searchWorker)searchWorker.postMessage({type:'remove',id:d.id})}
    else if(d.t==='purge'){for(const[k,v]of msgs)if(v.uid===d.uid){msgs.delete(k);if(searchWorker)searchWorker.postMessage({type:'remove',id:k})}profs.delete(d.uid);if(cardUid===d.uid)card.close();list.querySelectorAll('[data-uid="'+CSS.escape(d.uid)+'"]').forEach(x=>x.remove())}
    else if(d.t==='auth'){isAdmin=d.ok;drawRepBtn();sys(d.ok?'Admin mode on':d.locked?'Too many attempts, try later':'Wrong password');if(!d.ok)sess.del('zc_pw');if(wantGroup){wantGroup=false;if(d.ok)openGroup()}}
    else if(d.t==='err'&&d.e==='slow')sys('Slow down a little…');
    else if(d.t==='err'&&d.e==='filtered')sys(tr('Your message contains a word that is not allowed here.'));
    else if(d.t==='err'&&d.e==='nolinks')sys(tr('Links are not allowed in this chat right now.'));
    else if(d.t==='err'&&d.e==='locked'){setLock(d.until);sys(tr('The chat is locked right now.'))}
    else if(d.t==='err'&&d.e==='muted'){muteUntil=d.until;sys(tr('You are muted until')+' '+hhmm(d.until))}
    else if(d.t==='err'&&d.e==='no_bridge')sys(tr('The bridge needs TG_TOKEN and CHAT_BRIDGE on the Worker.'));
    else if(d.t==='err'&&d.e==='reserved'){sys('That name is reserved, pick another');askName()}
    else if(d.t==='banned'){banned=true;setStatus('You are banned');inp.disabled=true;send.disabled=true}};
  ws.onclose=()=>{if(pageLeaving||banned)return;setStatus(navigator.onLine===false?'Offline':'Reconnecting…');send.disabled=true;clearTimeout(timer);if(document.hidden)return; /* hidden tab: no retries (saves battery); visibilitychange reconnects */timer=setTimeout(connect,Math.min(15000,800*2**retry++)+Math.random()*400)};
  ws.onerror=()=>{try{ws.close()}catch(_){}};
}
// connection state: say so when the phone goes offline, and reconnect at once when it comes back
addEventListener('offline',()=>{if(!banned)setStatus('Offline');send.disabled=true});
document.addEventListener('visibilitychange',()=>{if(document.hidden||banned||!nick||(ws&&ws.readyState<=1))return;clearTimeout(timer);retry=0;connect()});
addEventListener('online',()=>{if(banned||!nick||(ws&&ws.readyState<=1))return;clearTimeout(timer);retry=0;connect()});
let typingCleanupTimer=setInterval(()=>{let ch=false;for(const[k,v]of typers)if(Date.now()-v.t>3500){typers.delete(k);ch=true}if(ch)drawTyping()},1000);
addEventListener('pagehide',()=>{
  pageLeaving=true;clearTimeout(timer);clearTimeout(imgTimer);clearInterval(typingCleanupTimer);typingCleanupTimer=null;
  if(searchWorker){searchWorker.terminate();searchWorker=null}
  if(messageObserver)messageObserver.disconnect();if(rowSync)rowSync.disconnect();
  if(ws){const old=ws;ws=null;old.onclose=null;try{old.close(1000,'page hidden')}catch(_){}}
});
addEventListener('pageshow',()=>{
  pageLeaving=false;
  if(!typingCleanupTimer)typingCleanupTimer=setInterval(()=>{let ch=false;for(const[k,v]of typers)if(Date.now()-v.t>3500){typers.delete(k);ch=true}if(ch)drawTyping()},1000);
  if(!banned&&nick&&(!ws||ws.readyState>1)){clearTimeout(timer);retry=0;connect()}
});
function drawTyping(){const n=[...typers.values()].map(v=>v.n);typing.textContent=!n.length?'':n.length===1?n[0]+' is typing…':n.length===2?n.join(' & ')+' are typing…':'Several people are typing…'}

// composer
const SHORT={fire:'🔥',heart:'❤️',lemon:'🍋',smile:'😄',joy:'😂',tada:'🎉',eyes:'👀',pray:'🙏','100':'💯',ok:'👌',sob:'😭',think:'🤔',check:'✅',x:'❌',rocket:'🚀',wave:'👋','+1':'👍','-1':'👎',star:'⭐',bug:'🐞'};
function resize(){inp.style.height='auto';inp.style.height=Math.min(120,inp.scrollHeight)+'px';cnt()}
// v175: character counter near the 500 limit
let ccEl;function cnt(){if(!ccEl){ccEl=el('span','ch-cc');ccEl.setAttribute('aria-hidden','true');$('form').appendChild(ccEl)}const n=inp.value.length;ccEl.textContent=n>=400?n+'/500':'';ccEl.classList.toggle('hot',n>=480)}
function submit(){
  let text=inp.value.trim();if(!text||!ws||ws.readyState!==1)return;
  const clr=()=>{inp.value='';store.set('zc_draft','');resize();send.disabled=true};
  if(text==='/rules'){rulesDlg.showModal();clr();return}
  if(text==='/faq'){clr();location.href='install.html';return}
  if(text==='/help'){clr();sys(L('الأوامر: /rules القواعد · /faq الأسئلة الشائعة · s/القديم/الجديد تعديل آخر رسالة ليك · :fire: إيموجي','Commands: /rules · /faq · s/old/new edits your last message · :fire: emoji shortcodes'));return}
  if(isAdmin&&text[0]==='/'&&adminCmd(text)){inp.value='';resize();send.disabled=true;return}
  if(isLocked()&&!isAdmin){sys(tr('The chat is locked right now.'));return}
  if(store.get('zc_rules')!==RULES_V&&text!=='/admin'){rulesDlg.showModal();return}
  if(text==='/admin'){sess.del('zc_pw');const token=sessionStorage.getItem('zadm');if(token)ws.send(JSON.stringify({t:'auth',token}));else sys('Sign in to the Admin Panel in this tab first, then return to chat.');inp.value='';resize();send.disabled=true;return}
  {const sm=text.match(/^s\/([^\/]+)\/([^\/]*)\/?$/);if(sm&&!editing){let own=null;for(const x of msgs.values())if(x.uid===myPid&&Date.now()-x.ts<12e4&&typeof x.text==='string'&&x.text.includes(sm[1])&&(!own||x.ts>own.ts))own=x;
    if(own){const nt=own.text.replace(sm[1],sm[2]).slice(0,500);if(nt.trim()){ws.send(JSON.stringify({t:'edit',id:own.id,text:nt}));clr();return}}}}
  if(editing){const em=editing;editing=null;if(text!==em.text)ws.send(JSON.stringify({t:'edit',id:em.id,text}));inp.value='';store.set('zc_draft','');resize();send.disabled=true;setReply(null);return}
  if(slowSecs&&!isAdmin&&!isMod&&Date.now()-lastSentAt<slowSecs*1000){sys('🐢 '+L('الوضع البطيء شغال، استنى '+Math.ceil((slowSecs*1000-(Date.now()-lastSentAt))/1000)+' ثانية','Slow mode is on, wait '+Math.ceil((slowSecs*1000-(Date.now()-lastSentAt))/1000)+' s'));return}
  lastSentAt=Date.now();try{navigator.vibrate&&navigator.vibrate(10)}catch(_){}
  text=text.replace(/:([a-z0-9_+]+):/g,(m,k)=>SHORT[k]||m);
  ws.send(JSON.stringify({t:'msg',text,reply:replyTo&&replyTo.id}));
  inp.value='';store.set('zc_draft','');resize();send.disabled=true;setReply(null);inp.focus();
}
inp.value=store.get('zc_draft')||'';
inp.addEventListener('input',()=>{store.set('zc_draft',inp.value);resize();send.disabled=!inp.value.trim()||!ws||ws.readyState!==1;
  if(ws&&ws.readyState===1&&Date.now()-lastTypingSent>2000&&inp.value){lastTypingSent=Date.now();ws.send(JSON.stringify({t:'typing'}))}});
inp.addEventListener('keydown',e=>{if(e.key==='Enter'&&!e.shiftKey&&!e.isComposing){e.preventDefault();submit()}});
$('form').addEventListener('submit',e=>{e.preventDefault();submit()});
function setReply(m){if(editing){editing=null;inp.value='';store.set('zc_draft','');resize()}replyTo=m;$('replyBar').hidden=!m;if(m){$('rN').textContent=m.nick;$('rT').textContent=m.text;inp.focus()}}
function startEdit(m){replyTo=null;editing=m;$('replyBar').hidden=false;$('rN').textContent=tr('Editing message');$('rT').textContent=m.text;inp.value=m.text;resize();send.disabled=false;inp.focus()}
$('rX').onclick=()=>setReply(null);
inp.addEventListener('keydown',e=>{if(e.key==='Escape'&&(replyTo||editing)){e.preventDefault();setReply(null)}});

// message actions
let pop;const closePop=()=>{if(pop){pop.remove();pop=null}};
list.addEventListener('click',e=>{
  {const lk=e.target.closest('a[href]');if(lk&&lk.closest('.ch-b')){try{const u=new URL(lk.href);if(u.host!==location.host&&!confirm(L('هتفتح رابط خارجي:\n','Open external link:\n')+u.host)){e.preventDefault();return}}catch(_){}}}
  const pf=e.target.closest('.pf-av,.pf-name');
  if(pf){closePop();openCard(pf.dataset.uid);return}
  const chip=e.target.closest('.ch-rc');
  if(chip){closePop();if(ws&&ws.readyState===1)ws.send(JSON.stringify({t:'react',id:+chip.dataset.id,e:chip.dataset.e}));return}
  const q=e.target.closest('.ch-q');
  if(q){const t=list.querySelector('[data-id="'+CSS.escape(String(q.dataset.go))+'"]');if(t){t.scrollIntoView({block:'center',behavior:'smooth'});t.classList.add('flash');setTimeout(()=>t.classList.remove('flash'),1200)}return}
  const w=e.target.closest('.ch-m');closePop();if(!w||!e.target.closest('.ch-b'))return;
  {const id=+w.dataset.id,now=Date.now();if(lastTap.id===id&&now-lastTap.t<320){lastTap={id:0,t:0};if(live())ws.send(JSON.stringify({t:'react',id,e:'❤️'}));try{navigator.vibrate&&navigator.vibrate(25)}catch(_){}{const h=el('span','ch-hp','❤️'),bb=w.querySelector('.ch-b');if(bb){bb.appendChild(h);setTimeout(()=>h.remove(),750)}}return}lastTap={id,t:now}}
  const m=msgs.get(+w.dataset.id);if(!m)return;
  pop=el('div','ch-pop');
  const bar=el('div','ch-emo');for(const x of EMO){const b=el('button',null,x);b.type='button';b.setAttribute('aria-label','React '+x);b.onclick=()=>{closePop();ws.send(JSON.stringify({t:'react',id:m.id,e:x}))};bar.appendChild(b)}pop.appendChild(bar);
  const ar=el('div','ch-ar'),rest=el('div','ch-rest');rest.hidden=true;
  const ib=(ic,t,f)=>{const b=el('button',null,ic);b.type='button';b.title=t;b.setAttribute('aria-label',t);b.onclick=()=>{closePop();f()};ar.appendChild(b)};
  const btn=(t,f,c)=>{const b=el('button',c,tr(t));b.onclick=()=>{closePop();f()};rest.appendChild(b)};
  btn('👤 Profile',()=>openCard(m.uid));
  ib('↩',L('رد','Reply'),()=>setReply(m));
  if(m.uid!==myPid)btn('🚩 Report',()=>{
    if(!confirm(tr('Report this message to the admins?')))return;
    if(live())ws.send(JSON.stringify({t:'report',id:m.id}));
  });
  const plain=!m.img&&!m.poll&&m.text&&m.text!=='📷'&&m.text!=='🎤';
  if(plain)ib('🌐',L('ترجم','Translate'),()=>{if(live())ws.send(JSON.stringify({t:'tr',id:m.id,to:document.documentElement.lang==='ar'?'ar':'en'}))});
  if(plain)ib('↪',L('تحويل','Forward'),()=>{inp.value=('↪ '+m.nick+': '+m.text).slice(0,500);setReply(null);resize();inp.dispatchEvent(new Event('input'));inp.focus()});
  if(plain&&(isAdmin||isMod||m.uid===myPid))btn('✅ '+(solved.has(m.id)?L('شيل علامة الحل','Unmark solved'):L('تم الحل','Mark solved')),()=>{if(live())ws.send(JSON.stringify({t:'solve',id:m.id}))});
  ib('🔖',savedGet().some(x=>x.id===m.id)?L('شيل من المحفوظات','Unsave'):L('حفظ','Save'),()=>toggleSave(m));
  ib('⧉',L('نسخ','Copy'),()=>{try{navigator.clipboard.writeText(m.text)}catch(_){}});
  btn('🔗 '+tr('Copy link'),()=>{try{navigator.clipboard.writeText(location.origin+location.pathname+'#m'+m.id)}catch(_){}});
  if(m.uid===myPid&&Date.now()-m.ts<12e4){
    btn('✎ '+tr('Edit'),()=>startEdit(m));
    btn('🗑 '+tr('Delete my message'),()=>{if(confirm(tr('Delete your message?')+'')&&live())ws.send(JSON.stringify({t:'delown',id:m.id}))},'dg');
  }
  if(isAdmin||isMod)btn('🛠️ '+L('احفظه كحل','Save as solution'),()=>ws.send(JSON.stringify({t:'soladd',id:m.id})));
  if(isMod&&!isAdmin&&!m.admin){btn('📌 Pin',()=>ws.send(JSON.stringify({t:'pin',id:m.id})));if(m.uid!==myPid){btn('🔇 Mute',()=>muteAsk(m.uid,m.nick));btn('⚠️ '+L('تحذير','Warn'),()=>{if(confirm(L('تبعت تحذير لـ ','Warn ')+m.nick+'?'))ws.send(JSON.stringify({t:'warn',uid:m.uid}))})}btn('🗑 Delete',()=>ws.send(JSON.stringify({t:'del',id:m.id})),'dg')}
  if(isAdmin&&m.uid!==myPid){btn('⭐ '+L('خليه مشرف','Make moderator'),()=>ws.send(JSON.stringify({t:'setmod',uid:m.uid,on:true})));btn(L('شيل الإشراف','Remove moderator'),()=>ws.send(JSON.stringify({t:'setmod',uid:m.uid,on:false})))}
  if(isAdmin){btn('📌 Pin',()=>ws.send(JSON.stringify({t:'pin',id:m.id})));if(m.uid!==myPid)btn('🔇 Mute',()=>muteAsk(m.uid,m.nick));if(m.uid!==myPid)btn('⚠️ '+L('تحذير','Warn'),()=>{if(confirm(L('تبعت تحذير لـ ','Warn ')+m.nick+'?'))ws.send(JSON.stringify({t:'warn',uid:m.uid}))});if(m.uid!==myPid)btn('👢 Kick',()=>kickAsk(m.uid,m.nick),'dg');btn('🗑 Delete',()=>ws.send(JSON.stringify({t:'del',id:m.id})),'dg');if(m.uid!==myPid)btn('⛔ Ban user',()=>{if(confirm('Ban '+m.nick+' and delete all their messages?'))ws.send(JSON.stringify({t:'ban',id:m.id}))},'dg')}
  const mb=el('button',null,'⋯');mb.type='button';mb.setAttribute('aria-label',L('المزيد','More'));mb.onclick=()=>{rest.hidden=!rest.hidden;place()};ar.appendChild(mb);pop.append(ar,rest);
  const c=$('chat');c.appendChild(pop);
  const place=()=>{const r=w.getBoundingClientRect(),cr=c.getBoundingClientRect(),mine=w.classList.contains('me');
    pop.style.top=Math.max(60,Math.min(r.bottom-cr.top+4,cr.height-pop.offsetHeight-70))+'px';
    pop.style[mine?'right':'left']='16px'};place();
});
document.addEventListener('click',e=>{if(pop&&!e.target.closest('.ch-m,.ch-pop'))closePop()});
let listScrollQueued=false;list.addEventListener('scroll',()=>{if(listScrollQueued)return;listScrollQueued=true;requestAnimationFrame(()=>{listScrollQueued=false;closePop();if(nearBottom()){unseen=0;down.hidden=true;mentQ.length=0;downM.hidden=true;markSeen()}if(list.scrollTop<60)loadOlder()})},{passive:true});
down.onclick=()=>{if(mentQ.length){const id=mentQ.shift(),t=list.querySelector('[data-id="'+CSS.escape(String(id))+'"]');if(t){t.scrollIntoView({block:'center',behavior:'smooth'});t.classList.add('flash');setTimeout(()=>t.classList.remove('flash'),1200)}downM.textContent='@'+mentQ.length;downM.hidden=!mentQ.length;if(!mentQ.length&&!unseen)down.hidden=true;return}toBottom()};

// ---- older messages: scroll to the top to load the next 40 ----
const oldestId=()=>{let m=Infinity;for(const k of msgs.keys())if(k<m)m=k;return m};
function loadOlder(){
  if(!hasMore||loadingOlder||!live()||!msgs.size)return;
  loadingOlder=true;ws.send(JSON.stringify({t:'older',before:oldestId()}));
  setTimeout(()=>{loadingOlder=false},8000);
}
function gotOlder(d){
  loadingOlder=false;hasMore=!!d.more;
  for(const p of Object.values(d.profiles||{}))profs.set(p.uid,p);
  const keep=[...msgs.values()],incoming=new Set(d.msgs.map(m=>m.id)),all=[...d.msgs,...keep.filter(m=>!incoming.has(m.id))].sort((a,b)=>a.id-b.id);
  // Preserve the first visible message as the scroll anchor; this survives variable-height media
  // and font changes better than relying only on total scrollHeight deltas.
  const anchor=[...list.querySelectorAll('.ch-m[data-id]:not(.z-vplaceholder)')].find(n=>{const r=n.getBoundingClientRect(),box=list.getBoundingClientRect();return r.bottom>box.top&&r.top<box.bottom});
  const anchorId=anchor&&anchor.dataset.id,anchorTop=anchor?anchor.getBoundingClientRect().top-list.getBoundingClientRect().top:0;
  const h=list.scrollHeight,top=list.scrollTop;
  addBatch(all,true);
  const restored=anchorId&&list.querySelector('.ch-m[data-id="'+CSS.escape(String(anchorId))+'"]');
  if(restored){const nextTop=restored.getBoundingClientRect().top-list.getBoundingClientRect().top;list.scrollTop+=nextTop-anchorTop}
  else list.scrollTop=list.scrollHeight-h+top;
}
// ---- search ----
const sDlg=$('searchDlg'),sInp=$('searchInp'),found=$('found'),searchHint=$('searchHint');let sTimer=0,searchFallbackTimer=0;
function searchState(text,busy=false){const result=String(text).match(/^Search results: (\d+)$/);searchHint.textContent=result&&/^ar/i.test(document.documentElement.lang)?'نتائج البحث: '+result[1]:tr(text);found.setAttribute('aria-busy',busy?'true':'false')}
function openSearch(){sInp.value='';found.textContent='';searchState('Type at least 2 characters to search.',false);sDlg.showModal();sInp.focus()}
function drawFound(d){
  if(d.q!==sInp.value.trim())return;
  found.textContent='';searchState(d.msgs.length?('Search results: '+d.msgs.length):'No messages found.',false);
  if(!d.msgs.length){found.appendChild(el('p','muted',tr('No messages found.')));return}
  for(const m of d.msgs){
    const b=el('button','ch-hit');b.type='button';b.setAttribute('role','listitem');
    const h=el('b',null,m.nick+' · '+new Date(m.ts).toLocaleString([],{day:'numeric',month:'short',hour:'2-digit',minute:'2-digit'}));
    const t=el('span',null);t.dir='auto';{const q=d.q.toLowerCase(),x=String(m.text),i=q?x.toLowerCase().indexOf(q):-1;if(i<0)t.textContent=x;else{t.append(x.slice(0,i),el('mark',null,x.slice(i,i+q.length)),x.slice(i+q.length))}}b.append(h,t);
    b.onclick=()=>{sDlg.close();const w=list.querySelector('[data-id="'+CSS.escape(String(m.id))+'"]');
      if(w){w.scrollIntoView({block:'center',behavior:'smooth'});w.classList.add('flash');setTimeout(()=>w.classList.remove('flash'),1400)}
      else sys(tr('That message is older than what is loaded. Scroll up to load more.'))};
    found.appendChild(b);
  }
}
sInp.addEventListener('input',()=>{clearTimeout(sTimer);clearTimeout(searchFallbackTimer);const q=sInp.value.trim();if(q.length<2){found.textContent='';searchState('Type at least 2 characters to search.',false);return}
  searchServerResponded=false;searchState('Searching messages…',true);
  sTimer=setTimeout(()=>{const worker=ensureSearchWorker();if(worker){const requestId=++searchRequest;worker.postMessage({type:'search',query:q,requestId})}if(live())ws.send(JSON.stringify({t:'search',q}));else searchState('Searching loaded messages…',true);searchFallbackTimer=setTimeout(()=>{if(!searchServerResponded&&sInp.value.trim()===q)searchState('Search is taking longer. Try again.',false)},7000)},250)});
$('searchForm').addEventListener('submit',e=>e.preventDefault());
$('searchX').onclick=()=>sDlg.close();
document.addEventListener('keydown',e=>{if(e.key==='Escape'&&sDlg.open)return;if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='k'){e.preventDefault();if(!sDlg.open)openSearch();return}if(e.key==='/'&&!e.ctrlKey&&!e.metaKey&&!e.altKey&&!sDlg.open){const t=e.target;if(t&&(/^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName)||t.isContentEditable))return;e.preventDefault();openSearch()}});
// ---- pinned message ----
const pinBar=$('pin');
function drawPin(p){
  pinned=p;
  let hidden=false;try{hidden=!!p&&localStorage.getItem('zc_pinx')===String(p.ts)}catch(_){}
  pinBar.hidden=!p||hidden;if(!p)return;
  const all=[p,...(p.more||[])],c=all[pinAt%all.length];$('pinT').textContent=(all.length>1?'('+(pinAt%all.length+1)+'/'+all.length+') ':'')+c.nick+': '+c.text;
  $('pinX').setAttribute('aria-label',isAdmin?tr('Unpin'):tr('Hide'));
}
$('pinX').onclick=()=>{if(isAdmin&&live()){ws.send(JSON.stringify({t:'unpin'}));return}if(pinned)store.set('zc_pinx',String(pinned.ts));pinBar.hidden=true};
$('pinB').onclick=()=>{if(!pinned)return;const all=[pinned,...(pinned.more||[])],c=all[pinAt%all.length],w=list.querySelector('[data-id="'+CSS.escape(String(c.id))+'"]');if(all.length>1){pinAt++;drawPin(pinned)}if(w){w.scrollIntoView({block:'center',behavior:'smooth'});w.classList.add('flash');setTimeout(()=>w.classList.remove('flash'),1200)}};
// ---- rules (shown before the first message) ----
const RULES_V='1',rulesDlg=$('rulesDlg');
$('rulesForm').addEventListener('submit',()=>{store.set('zc_rules',RULES_V);setTimeout(()=>{if(inp.value.trim())submit()},0)});
// ---- chat lock ----
const lockBar=$('lockBar');
const isLocked=()=>lockUntil>Date.now();
function setLock(until){
  lockUntil=until||0;clearTimeout(lockTimer);
  const on=isLocked()&&!isAdmin;
  lockBar.hidden=!isLocked();
  if(isLocked())lockBar.textContent='🔒 '+tr('The admins locked the chat until')+' '+hhmm(lockUntil);
  inp.disabled=on||banned;send.disabled=on||!inp.value.trim();
  if(isLocked())lockTimer=setTimeout(()=>setLock(0),Math.max(1000,lockUntil-Date.now()+500));
}
// ---- mentions: highlight, tab title, system notification when the tab is hidden ----
function pingMention(id){
  const w=list.querySelector('[data-id="'+CSS.escape(String(id))+'"]'),m=msgs.get(id);
  if(w)w.classList.add('mentioned');
  if(!document.hidden&&!nearBottom()){mentQ.push(id);down.hidden=false;downM.hidden=false;downM.textContent='@'+mentQ.length}
  if(document.hidden){
    mentionN++;document.title='('+mentionN+') '+baseTitle;
    if(m&&!dndOn()&&self.Notification&&Notification.permission==='granted')try{new Notification(m.nick,{body:m.text.slice(0,120),tag:'zc-mention',icon:'icon-192.png'})}catch(_){}
  }else if(!nearBottom())sys(tr('Someone mentioned you or replied to you.'));
  try{!dndOn()&&navigator.vibrate&&navigator.vibrate(80)}catch(_){}
}
document.addEventListener('visibilitychange',()=>{if(!document.hidden){mentionN=0;document.title=groupInfo?groupName():baseTitle;if(nearBottom())markSeen()}});
// ---- reports (separate from the website suggestions; admins only) ----
const repDlg=$('repDlg'),repList=$('repList');let repBtn;
function drawRepBtn(){
  const host=document.querySelector('.ch-id');if(!host)return;
  if(!repBtn){more();repBtn=el('button','ch-mi');repBtn.type='button';repBtn.setAttribute('role','menuitem');repBtn.onclick=()=>{wantReports=true;if(live())ws.send(JSON.stringify({t:'reports'}))};more().appendChild(repBtn)}
  repBtn.hidden=!isAdmin;repBtn.replaceChildren(icon('flag'),el('span','',tr('Reported messages')));if(repN)repBtn.append(el('span','ch-n',String(repN)));moreBtn.dataset.n=isAdmin?String(repN):'0';
}
function gotReports(d){
  repN=d.n||0;drawRepBtn();
  if(!d.list||!wantReports)return;
  wantReports=false;repList.textContent='';
  if(!d.list.length)repList.appendChild(el('p','muted',tr('No reports.')));
  for(const r of d.list){
    const row=el('div','ch-hit');
    const h=el('b',null,r.nick+' · ×'+r.c);const t=el('span',null,r.text);t.dir='auto';row.append(h,t);
    const acts=el('div','ch-row');
    const mk=(txt,f,c)=>{const b=el('button','pf-btn'+(c?' '+c:''),txt);b.type='button';b.onclick=f;acts.appendChild(b)};
    mk(tr('Delete message'),()=>{ws.send(JSON.stringify({t:'del',id:r.mid}));ws.send(JSON.stringify({t:'rdel',mid:r.mid}));row.remove()},'dg');
    mk(tr('Dismiss'),()=>{ws.send(JSON.stringify({t:'rdel',mid:r.mid}));row.remove()});
    row.appendChild(acts);repList.appendChild(row);
  }
  if(!repDlg.open)repDlg.showModal();
}
$('repX').onclick=()=>repDlg.close();
// ---- owner tools: slash commands in the message box (after /admin) and the mute prompt ----
function muteAsk(uid,name){
  const v=prompt(tr('Mute for how many minutes? (0 = unmute)')+' '+name,'10');if(v===null)return;
  const n=parseInt(v,10);if(Number.isFinite(n)&&n>=0&&live())ws.send(JSON.stringify({t:'mute',uid,mins:n}));
}
function kickAsk(uid,name){
  const v=prompt(tr('Remove from the chat for how many minutes?')+' '+name,'60');if(v===null)return;
  const n=parseInt(v,10);if(Number.isFinite(n)&&n>0&&live())ws.send(JSON.stringify({t:'kick',uid,mins:n}));
}
// group editor (owner only): asks for the admin password the first time
const gDlg=$('grpDlg');let gAv,wantGroup=false,gSaving=0; // gAv: undefined = keep, '' = remove
function paintGroup(){
  const a=$('gAv'),src=gAv===undefined?groupInfo&&groupInfo.av:gAv;a.textContent='';a.style.background='var(--a)';a.style.color='#fff';
  if(src){const i=el('img');i.src=src;i.alt='';a.appendChild(i)}else a.textContent='Z';
}
function openGroup(){
  gAv=undefined;$('gName').value=(groupInfo&&groupInfo.name)||'ZesT community';$('gDesc').value=(groupInfo&&groupInfo.desc)||'';
  $('gErr').textContent='';$('gFile').value='';$('gSave').disabled=false;paintGroup();gDlg.showModal();
}
function editGroup(){
  if(!live()){sys(tr('Not connected, try again'));return}
  if(isAdmin){openGroup();return}
  const token=sessionStorage.getItem('zadm');if(token){wantGroup=true;ws.send(JSON.stringify({t:'auth',token}))}else sys('Sign in to the Admin Panel in this tab first, then return to chat.')
}
function groupError(t){clearTimeout(gSaving);gSaving=0;$('gSave').disabled=false;$('gErr').textContent=tr(t)}
$('gFile').onchange=async e=>{const f=e.target.files[0];if(!f)return;try{gAv=await shrink(f);$('gErr').textContent='';paintGroup()}catch(_){$('gErr').textContent=tr('This photo could not be used')}};
$('gDel').onclick=()=>{gAv='';$('gFile').value='';paintGroup()};
$('gCancel').onclick=()=>gDlg.close();
$('grpForm').addEventListener('submit',e=>{
  e.preventDefault();const name=$('gName').value.trim();if(!name)return;
  if(!live()){groupError('Not connected, try again');return}
  $('gSave').disabled=true;$('gErr').textContent='';
  gSaving=setTimeout(()=>groupError('Not saved, try again'),8000);
  ws.send(JSON.stringify({t:'group',name,desc:$('gDesc').value,av:gAv}));
});
// group name / description / photo (set by the owner, shown to everybody)
const groupFile=document.createElement('input');groupFile.type='file';groupFile.accept='image/*';groupFile.hidden=true;document.body.appendChild(groupFile);
groupFile.onchange=async e=>{const f=e.target.files[0];if(!f)return;try{const av=await shrink(f);if(live())ws.send(JSON.stringify({t:'group',av}))}catch(_){sys(tr('This photo could not be used'))}};
const groupName=()=>(groupInfo&&groupInfo.name)||'ZesT community';
function fillLogo(lg,av){lg.textContent='';if(av){const im=el('img');im.src=av;im.alt='';im.style.cssText='width:100%;height:100%;border-radius:inherit;object-fit:cover';lg.appendChild(im)}else lg.textContent='Z'}
function drawGroup(g){
  groupInfo=g||null;store.set('zc_group',JSON.stringify(groupInfo)); // kept so the header is right while reconnecting
  const name=groupName(),av=g&&g.av;
  document.querySelector('.ch-ti b').textContent=name;$('onT').textContent=name;
  document.title=name;
  fillLogo(document.querySelector('nav .ch-id .logo i'),av);
  document.querySelector('.mm-logo').src=av||'icon-192.png';
}
function adminCmd(text){
  const [c,...r]=text.split(/\s+/),arg=r.join(' ');
  const go=o=>{if(live())ws.send(JSON.stringify(o));return true};
  switch(c){
    case '/pin':return arg?go({t:'pin',text:arg}):false;
    case '/unpin':return go({t:'unpin'});
    case '/lock':return go({t:'lock',mins:parseInt(arg,10)||30});
    case '/unlock':return go({t:'lock',mins:0});
    case '/helper':{const[op,...w]=r;if((op==='add'||op==='rm')&&w.length)return go({t:'sethelper',nick:w.join(' '),on:op==='add'});return false}
    case '/slow':return go({t:'slow',secs:arg===''?10:Math.max(0,Math.min(3600,parseInt(arg,10)||0))}); // /slow 10 · /slow off
    case '/filter':{const[op,...w]=r;if(op==='list')return go({t:'filter',op:'list'});if((op==='add'||op==='rm')&&w.length)return go({t:'filter',op,v:w.join(' ')});return false}
    case '/links':return /^(on|off)$/.test(arg)?go({t:'filter',op:'links',on:arg==='on'}):false;
    case '/bridge':return /^(on|off)$/.test(arg)?go({t:'bridge',on:arg==='on'}):go({t:'bridge'});
    case '/reports':wantReports=true;return go({t:'reports'});
    case '/group':{ // /group name X · /group desc X · /group photo · /group photo rm
      const[op,...w]=r,v=w.join(' ');
      if(op==='name'&&v)return go({t:'group',name:v});
      if(op==='desc')return go({t:'group',desc:v});
      if(op==='photo'&&w[0]==='rm')return go({t:'group',av:''});
      if(op==='photo'){groupFile.value='';groupFile.click();return true}
      sys('/group name text · /group desc text · /group photo · /group photo rm');return true}
    case '/cmd':{ // /cmd add name reply text · /cmd rm name · /cmd list
      const[op,name,...w]=r;
      if(op==='list')return go({t:'botcmd',op:'list'});
      if(op==='rm'&&name)return go({t:'botcmd',op:'rm',name});
      if(op==='add'&&name&&w.length)return go({t:'botcmd',op:'add',name,text:w.join(' ')});
      sys('/cmd add name reply text · /cmd rm name · /cmd list');return true}
    case '/help':sys('/pin text · /unpin · /lock [min] · /unlock · /slow [sec|off] · /filter add|rm|list word · /links on|off · /bridge on|off · /reports · /group name|desc|photo · /cmd add|rm|list · /helper add|rm name · (mute / kick / ban: tap a name or a message)');return true;
  }
  return false;
}

// ---- permalink to a message: chat.html#m123 ----
function goHash(){
  const h=/^#m(\d+)$/.exec(location.hash);if(!h)return false;
  const w=list.querySelector('[data-id="'+h[1]+'"]');
  if(!w){sys(tr('That message is older than what is loaded. Scroll up to load more.'));return false}
  w.scrollIntoView({block:'center'});w.classList.add('flash');setTimeout(()=>w.classList.remove('flash'),1600);return true;
}
addEventListener('hashchange',goHash);
// ---- members page (Telegram style): photo, name, status, rank tag. Opens at once from the last saved list. ----
const onDlg=$('onDlg'),onList=$('onList'),onQ=$('onQ'),onMore=$('onMore'),onHead=$('onHead');
let memOff=0,memQ='',memTimer=0;
function askUsers(){if(live()&&Date.now()-usersAt>3000)ws.send(JSON.stringify({t:'users'}))}
// rank tag: the owner is ADMIN; everybody else earns a level from how many messages they wrote
const RANKS=[[500,'Legend','#f0a43a'],[100,'Veteran','#b794ff'],[20,'Regular','#4fd1e6'],[1,'Member','#6ee7a0'],[0,'Newcomer','#8a94b8']];
function rankOf(u){if(u.admin)return['ADMIN','#ff7b7b'];for(const[n,l,c]of RANKS)if((u.count||0)>=n)return[tr(l),c];return[tr('Newcomer'),'#8a94b8']}
function ago(ts){
  const s=Math.max(0,(Date.now()-ts)/1000);
  if(s<90)return tr('last seen just now');
  const m=Math.round(s/60);if(m<60)return tr('last seen')+' '+m+' '+tr('min ago');
  const h=Math.round(m/60);if(h<24)return tr('last seen')+' '+h+' '+tr('h ago');
  const d=Math.round(h/24);return d<30?tr('last seen')+' '+d+' '+tr('d ago'):tr('last seen a long time ago');
}
function loadMembers(){if(live())ws.send(JSON.stringify({t:'members',offset:memOff,q:memQ}))}
function openMembers(){
  memQ='';onQ.value='';memOff=0;$('mmSw').hidden=true;
  if(!onDlg.open)onDlg.showModal();
  let c=null;try{c=JSON.parse(store.get('zc_mem')||'null')}catch(_){}
  if(c&&c.list&&c.list.length)showMembers(c,true);else{onList.textContent='';onMore.hidden=true;onHead.textContent=live()?'…':tr('Connecting…')}
  if(live())loadMembers();
}
function showMembers(d,cached){
  onHead.textContent=d.total+' '+tr('members')+', '+d.online+' '+tr('online');
  if(!d.offset){onList.textContent=''}
  if(!d.list.length&&!d.offset)onList.appendChild(el('p','mm-empty',tr('No members found.')));
  const need=[];
  for(const u of d.list){
    const b=el('button','mm-row');b.type='button';b.setAttribute('role','listitem');
    const a=el('span','pf-av mm-av');a.dataset.uid=u.uid;paint(a,profs.get(u.uid)||u);
    if(u.hasav&&!(profs.get(u.uid)&&profs.get(u.uid).av))need.push(u.uid);
    const t=el('span','mm-t'),n=el('span','mm-n');n.dir='auto';n.textContent=u.nick+(u.uid===myPid?' ('+tr('you')+')':'');
    const on=u.online&&!cached;
    t.append(n,el('span','mm-s'+(on?' on':''),on?tr('online'):u.hs?L('آخر ظهور مخفي','Last seen hidden'):ago(u.seen)));
    const[rl,rc]=rankOf(u),tag=el('span','mm-tag',rl);tag.style.color=rc;tag.style.background=rc+'26';
    const ex=[];if(u.helper)ex.push('🛡️');if(u.sw)ex.push('✅'+u.sw);
    if(ex.length){const x=el('span','mm-tag',ex.join(' '));x.title=L('مساعد معتمد · حلول الأسبوع','Verified helper · solutions this week');x.style.color='#4ade80';x.style.background='#4ade8026';b.append(a,t,x,tag)}else b.append(a,t,tag);b.onclick=()=>{onDlg.close();openCard(u.uid)};onList.appendChild(b);
  }
  if(!cached){memOff=d.offset+d.list.length;onMore.hidden=memOff>=d.found}
  else onMore.hidden=true;
  if(need.length&&live()&&!cached)ws.send(JSON.stringify({t:'whos',uids:need}));
}
function gotMembers(d){
  if(d.offset===0&&!memQ){store.set('zc_mem',JSON.stringify({total:d.total,online:d.online,found:d.found,offset:0,list:d.list}))}
  if(!onDlg.open||d.offset!==memOff)return;
  showMembers(d,false);
}
onMore.onclick=()=>loadMembers();
onQ.addEventListener('input',()=>{clearTimeout(memTimer);memTimer=setTimeout(()=>{memQ=onQ.value.trim();memOff=0;loadMembers()},350)});
$('onX').onclick=()=>onDlg.close();
$('mmChat').onclick=()=>{onDlg.close();inp.focus()};
$('mmSearch').onclick=()=>{const s=$('mmSw');s.hidden=!s.hidden;if(!s.hidden)onQ.focus();else{onQ.value='';memQ='';memOff=0;loadMembers()}};
$('mmShare').onclick=()=>{const u=location.origin+location.pathname;if(navigator.share)navigator.share({title:groupName(),url:u}).catch(()=>{});else{try{navigator.clipboard.writeText(u);onHead.textContent=tr('Link copied')}catch(_){}}};
// ---- @mention suggestions ----
const ac=el('div','ch-ac');ac.hidden=true;ac.setAttribute('role','listbox');$('chat').insertBefore(ac,$('form'));
let acItems=[],acRange=null;
function acQuery(){
  const pos=inp.selectionStart,before=inp.value.slice(0,pos),m=/(^|\s)@([^\s@]{0,20})$/.exec(before);
  return m?{q:m[2],start:pos-m[2].length-1,end:pos}:null;
}
function drawAc(){
  const r=acQuery();acRange=r;
  if(!r){ac.hidden=true;return}
  const q=r.q.toLowerCase(),seen=new Set(),names=[];
  const add1=(u,n)=>{if(!n||u===myPid||seen.has(n.toLowerCase()))return;seen.add(n.toLowerCase());names.push(n)};
  for(const u of usersList)add1(u.uid,u.nick);
  for(const m of [...msgs.values()].reverse())add1(m.uid,m.nick);
  add1('_staff',L('المشرفين','admins')); // v178: @admins pings the staff
  acItems=names.filter(n=>n.toLowerCase().startsWith(q)).slice(0,5);
  ac.textContent='';
  if(!acItems.length){ac.hidden=true;return}
  for(const n of acItems){const b=el('button',null,'@'+n);b.type='button';b.setAttribute('role','option');b.addEventListener('mousedown',e=>e.preventDefault());b.onclick=()=>pickAc(n);ac.appendChild(b)}
  ac.hidden=false;
}
function pickAc(n){
  if(!acRange)return;
  inp.value=inp.value.slice(0,acRange.start)+'@'+n+' '+inp.value.slice(acRange.end);
  const p=acRange.start+n.length+2;inp.setSelectionRange(p,p);ac.hidden=true;inp.dispatchEvent(new Event('input'));inp.focus();
}
inp.addEventListener('input',()=>{if(acQuery())askUsers();drawAc()});
inp.addEventListener('keydown',e=>{if(!ac.hidden){if(e.key==='Tab'&&acItems.length){e.preventDefault();pickAc(acItems[0])}else if(e.key==='Escape'){ac.hidden=true}}});
inp.addEventListener('blur',()=>setTimeout(()=>{ac.hidden=true},150));
// ---- emoji picker for the message box ----
const EP=['😀','😂','🤣','😊','😍','😎','🤔','😅','😢','😭','😡','🥳','👍','👎','👏','🙏','💪','🔥','✨','❤️','💙','💯','🎉','🚀','✅','❌','⚡','📱','🔧','🐛','👀','😴'];
const epBtn=el('button','ch-eb','😊');epBtn.type='button';epBtn.setAttribute('aria-label',tr('Emoji'));epBtn.title=tr('Emoji');epBtn.setAttribute('aria-expanded','false');
$('form').insertBefore(epBtn,$('send'));
const ep=el('div','ch-ep');ep.hidden=true;$('chat').insertBefore(ep,$('form'));
for(const x of EP){const b=el('button',null,x);b.type='button';b.addEventListener('mousedown',e=>e.preventDefault());b.onclick=()=>{
  const a=inp.selectionStart==null?inp.value.length:inp.selectionStart,z=inp.selectionEnd==null?a:inp.selectionEnd;
  if(inp.value.length-(z-a)+x.length>500)return;
  inp.value=inp.value.slice(0,a)+x+inp.value.slice(z);inp.setSelectionRange(a+x.length,a+x.length);inp.dispatchEvent(new Event('input'));inp.focus()};ep.appendChild(b)}
const STK=['🫠','🥺','😤','🤩','🫣','😈','🤡','👻','🦄','🐱','🐢','🍕','☕','🎮','📱','🛠️','🏆','💎','🌙','⭐'];
{const sw=el('div','ch-stks');sw.append(el('small','',L('ستيكرز · بتتبعت فورًا','Stickers · sent right away')));
for(const x of STK){const b=el('button',null,x);b.type='button';b.addEventListener('mousedown',e=>e.preventDefault());b.onclick=()=>{
  if(!live())return sys(L('مفيش اتصال','Not connected'));
  if(isLocked()&&!isAdmin)return sys(tr('The chat is locked right now.'));
  if(store.get('zc_rules')!==RULES_V){ep.hidden=true;return rulesDlg.showModal()}
  if(slowSecs&&!isAdmin&&!isMod&&Date.now()-lastSentAt<slowSecs*1000)return sys('🐢 '+L('الوضع البطيء شغال','Slow mode is on'));
  lastSentAt=Date.now();ws.send(JSON.stringify({t:'msg',text:x,reply:replyTo&&replyTo.id}));setReply(null);ep.hidden=true;epBtn.setAttribute('aria-expanded','false')};sw.appendChild(b)}
ep.appendChild(sw)}
epBtn.onclick=()=>{ep.hidden=!ep.hidden;epBtn.setAttribute('aria-expanded',String(!ep.hidden))};
document.addEventListener('click',e=>{if(!ep.hidden&&!ep.contains(e.target)&&e.target!==epBtn){ep.hidden=true;epBtn.setAttribute('aria-expanded','false')}});
document.addEventListener('keydown',e=>{if(e.key==='Escape'&&!ep.hidden){ep.hidden=true;epBtn.setAttribute('aria-expanded','false')}});

// ---- v170: attach button, mic button (shows when the box is empty), quick bar under the header ----
const attBtn=el('button','ch-eb','📎');attBtn.type='button';attBtn.setAttribute('aria-label',L('إرفاق','Attach'));
$('form').insertBefore(attBtn,epBtn);
const ap=el('div','ch-ap');ap.hidden=true;$('chat').insertBefore(ap,$('form'));
const needLive=()=>{if(!live()){sys(L('مفيش اتصال','Not connected'));return false}if(store.get('zc_rules')!==RULES_V){rulesDlg.showModal();return false}return true};
const apPoll=pbtn('pf-btn',null,'📊 '+L('استطلاع','Poll'),()=>{ap.hidden=true;newPoll()});apPoll.hidden=true;
ap.append(pbtn('pf-btn',null,'📷 '+L('صورة','Photo'),()=>{ap.hidden=true;if(needLive()){chatFile.value='';chatFile.click()}}),pbtn('pf-btn',null,'🎤 '+L('تسجيل صوتي','Voice message'),()=>{ap.hidden=true;record()}),apPoll);
attBtn.onclick=()=>{apPoll.hidden=!isAdmin;ap.hidden=!ap.hidden;ep.hidden=true;epBtn.setAttribute('aria-expanded','false')};
document.addEventListener('click',e=>{if(!ap.hidden&&!ap.contains(e.target)&&e.target!==attBtn)ap.hidden=true});
const mic=el('button','ch-send ch-mic');mic.type='button';mic.setAttribute('aria-label',L('تسجيل صوتي','Voice message'));
mic.textContent='🎙️';mic.style.fontSize='1.2rem';
$('form').appendChild(mic);mic.onclick=()=>{if(inp.disabled)return;record()};
const cc=el('small','ch-cc');cc.hidden=true;$('chat').insertBefore(cc,$('form'));inp.addEventListener('input',()=>{const n=inp.value.length;cc.hidden=n<400;cc.textContent=n+'/500'});
const syncMic=()=>$('form').classList.toggle('empty',!inp.value.trim());syncMic();
new MutationObserver(syncMic).observe(send,{attributes:true,attributeFilter:['disabled']});inp.addEventListener('input',syncMic);
inp.addEventListener('paste',async e=>{const f=[...((e.clipboardData&&e.clipboardData.files)||[])].find(x=>/^image\//.test(x.type));if(!f)return;e.preventDefault();if(!needLive())return;
  try{const img=await shrinkPost(f);ws.send(JSON.stringify({t:'msg',img,text:inp.value.trim(),reply:replyTo&&replyTo.id}));inp.value='';store.set('zc_draft','');resize();setReply(null);syncMic()}catch(_){sys(L(...PERR.bad_post))}});
const EMN={fire:'🔥',heart:'❤️',love:'😍',lol:'😂',ok:'👌',yes:'✅',no:'❌',like:'👍',dislike:'👎',clap:'👏',pray:'🙏',cry:'😭',think:'🤔',cool:'😎',party:'🥳',rocket:'🚀',star:'⭐',bug:'🐛',phone:'📱',tools:'🛠️',eyes:'👀',wow:'😮',angry:'😡',sleep:'😴',smile:'😊',hundred:'💯',warn:'⚠️',zap:'⚡'};
inp.addEventListener('input',()=>{const v=inp.value;if(v.indexOf(':')<0)return;const n=v.replace(/:([a-z]{2,10}):/g,(a,k)=>EMN[k]||a);if(n!==v){const p=inp.selectionStart,d=n.length-v.length;inp.value=n;inp.setSelectionRange(p+d,p+d);inp.dispatchEvent(new Event('input'))}});
{const qa=el('div','ch-qa');
for(const[ic,l,f]of[['🔍',['بحث','Search'],openSearch],['👥',['الأعضاء','Members'],()=>openMembers()],['🔖',['محفوظات','Saved'],()=>openSaved()]]){const b=el('button',null,ic);b.type='button';b.append(el('span','',L(l[0],l[1])));b.onclick=f;qa.appendChild(b)}
$('chat').insertBefore(qa,$('pin'))}

// name dialog
const dlg=$('nameDlg'),nInp=$('nameInp');
function askName(){nInp.value=nick;if(dlg.showModal)dlg.showModal();else{const n=prompt('Pick a name');if(n)setNick(n)}}
function setNick(n){n=n.trim().slice(0,20);if(!n)return;const changed=n!==nick;nick=n;store.set('zc_nick',nick);if(changed&&ws&&ws.readyState===1){ws.send(JSON.stringify({t:'join',uid,nick,color}))}else if(!ws)connect()}
$('nameForm').addEventListener('submit',()=>setNick(nInp.value));

// profile card
const card=$('cardDlg');let cardUid='';
function drawCard(p){
  paint($('cAv'),p);$('cName').textContent=p.nick+(p.admin?' · ADMIN':'')+(p.helper?' · 🛡️ '+L('مساعد معتمد','Verified helper'):'');$('cBio').textContent=p.na?L('الملف الشخصي غير متاح','Profile not available'):(p.bio||'');
  $('cMeta').textContent=p.joined?'Joined '+new Date(p.joined).toLocaleDateString([],{day:'numeric',month:'short',year:'numeric'})+' · '+p.count+(p.count===1?' message':' messages'):'';
  const acts=$('cActs');acts.textContent='';
  const btn=(t,f,c)=>{const b=el('button','pf-btn'+(c?' '+c:''),t);b.type='button';b.onclick=f;acts.appendChild(b)};
  if(!p.bot)btn('👤 '+L('الصفحة الشخصية','View profile'),()=>{card.close();openPage(p.uid)});
  if(p.uid===myPid)btn('✎ Edit profile',()=>{card.close();openEdit()});
  else btn('@ Mention',()=>{card.close();inp.value=(inp.value?inp.value.trimEnd()+' ':'')+'@'+p.nick+' ';inp.dispatchEvent(new Event('input'));inp.focus()});
  if(isAdmin&&p.uid!==myPid){
    if(!p.bot)btn(p.helper?'🛡️ '+L('شيل شارة المساعد','Remove helper badge'):'🛡️ '+L('شارة مساعد معتمد','Give helper badge'),()=>{if(live())ws.send(JSON.stringify({t:'sethelper',uid:p.uid,on:!p.helper}))});
    btn('🔇 Mute',()=>{card.close();muteAsk(p.uid,p.nick)},'dg');
    btn('👢 Kick',()=>{card.close();kickAsk(p.uid,p.nick)},'dg');
    btn('Remove photo & bio',()=>ws.send(JSON.stringify({t:'wipe',uid:p.uid})),'dg');
    btn('⛔ Ban user',()=>{if(confirm('Ban '+p.nick+' and delete all their messages?')){ws.send(JSON.stringify({t:'ban',uid:p.uid}));card.close()}},'dg');
  }
  if(p.uid!==myPid&&!p.bot){
    btn(isFollowed(p.uid)?'🔕 '+L('إلغاء المتابعة','Unfollow'):'🔔 '+L('متابعة','Follow'),()=>{toggleFollow(p);drawCard(p)});
    btn(muted.has(p.uid)?'🔊 '+L('فك الكتم','Unmute'):'🙈 '+L('كتم عندي','Mute for me'),()=>{setMute(p.uid,!muted.has(p.uid));drawCard(p)});
    btn(blockedSet.has(p.uid)?'✅ '+L('فك الحظر','Unblock'):'🚫 '+L('حظر (مايشوفش بروفايلي)','Block (can\'t see my profile)'),()=>{if(live())ws.send(JSON.stringify({t:'block',uid:p.uid,on:!blockedSet.has(p.uid)}))});
  }
  btn('Close',()=>card.close());
}
function openCard(u){
  const p=profs.get(u)||{uid:u,nick:'…'};cardUid=u;drawCard(p);card.showModal();who(u);
}
card.addEventListener('click',e=>{if(e.target===card)card.close()});

// my profile
const edit=$('editDlg');let pending=null,newAv; // newAv: undefined = keep, '' = remove
function preview(){const old=profs.get(myPid)||{};paint($('eAv'),{uid:myPid,nick:$('eName').value||nick,color:pending.color,av:newAv===undefined?old.av:newAv})}
function openEdit(){
  const old=profs.get(myPid)||{};newAv=undefined;pending={nick,color};
  $('eName').value=nick;$('eBio').value=old.bio||'';$('eErr').textContent='';$('eFile').value='';$('eSave').disabled=false;
  const box=$('eColors');box.textContent='';
  for(const c of COLORS){const b=el('button',c===pending.color?'on':'');b.type='button';b.style.background=c;b.setAttribute('aria-label','Color '+c);
    b.onclick=()=>{pending.color=c;[...box.children].forEach(x=>x.className=x===b?'on':'');preview()};box.appendChild(b)}
  fillInfo();preview();edit.showModal();
}
// the photo is cropped to a square and shrunk in the browser; only the small copy is sent
async function shrink(file){
  const url=URL.createObjectURL(file);
  try{
    const img=new Image();img.src=url;await img.decode();
    const side=Math.min(img.naturalWidth,img.naturalHeight);
    for(const[size,q]of[[128,.82],[112,.72],[96,.65],[80,.55]]){
      const c=document.createElement('canvas');c.width=c.height=size;const x=c.getContext('2d');
      x.fillStyle='#fff';x.fillRect(0,0,size,size);
      x.drawImage(img,(img.naturalWidth-side)/2,(img.naturalHeight-side)/2,side,side,0,0,size,size);
      const out=c.toDataURL('image/jpeg',q);if(out.length<=14000)return out;
    }
    throw new Error('too big');
  }finally{URL.revokeObjectURL(url)}
}
// img-src in _headers allows blob: and data:
$('eFile').onchange=async e=>{const f=e.target.files[0];if(!f)return;try{newAv=await shrink(f);$('eErr').textContent='';preview()}catch(_){$('eErr').textContent='This photo could not be used'}};
$('eDel').onclick=()=>{newAv='';$('eFile').value='';preview()};
$('eName').oninput=preview;
$('eCancel').onclick=()=>edit.close();
$('editForm').addEventListener('submit',e=>{
  e.preventDefault();const n=$('eName').value.trim().slice(0,20);if(!n)return;
  if(!live()){$('eErr').textContent='Not connected, try again';return}
  pending.nick=n;$('eSave').disabled=true;$('eErr').textContent='';
  pending.msg={t:'profile',nick:n,color:pending.color,bio:$('eBio').value,av:newAv};
  // the extra details go first; the profile follows once the server accepted them (only if the page data is loaded)
  if(infoReady)ws.send(JSON.stringify({t:'pinfo',uname:xU.value,phone:xP.value,bday:xB.value,sp:xSP.checked,sb:xSB.checked,hs:xHS.checked}));
  else ws.send(JSON.stringify(pending.msg));
});
// ---- profile page ----
function L(ar,en){return document.documentElement.lang==='ar'?ar:en}
const PERR={impersonate:['الاسم ده شبه اسم أدمن أو مشرف، اختار اسم تاني','That name is too close to an admin or moderator name'],bad_uname:['اليوزر: 3 لـ 20 حرف إنجليزي أو رقم أو _','Username: 3-20 letters, numbers or _'],uname_taken:['اليوزر ده مستخدم','That username is taken'],bad_phone:['رقم الموبايل مش صحيح','That phone number is not valid'],bad_bday:['تاريخ الميلاد مش صحيح','That birthday is not valid'],bad_post:['الصورة دي ماتنفعش','This photo could not be used'],post_slow:['استنى شوية قبل البوست اللي بعده','Wait a little before the next post'],post_full:['الحد 9 بوستات، امسح واحد الأول','9 posts at most, delete one first']};
const meDlg=document.body.appendChild(el('dialog','ch-dlg ch-mem pg'));
let pageUid='',pageData=null,pageTab=0,infoReady=false;
function field(label,type,max){const l=el('label','pf-l',''),s=el('span'),i=el('input');i.type=type;if(max)i.maxLength=max;l.append(s,i);return[l,s,i]}
function check(){const l=el('label','pg-ck'),i=el('input'),s=el('span');i.type='checkbox';l.append(i,s);return[l,s,i]}
const[uL,uS,xU]=field('','text',21),[pL,pS,xP]=field('','tel',20),[pcL,pcS,xSP]=check(),[bL,bS,xB]=field('','date'),[bcL,bcS,xSB]=check(),[hsL,hsS,xHS]=check();
const xBox=el('div');xBox.append(uL,pL,pcL,bL,bcL,hsL);$('editForm').insertBefore(xBox,$('eErr'));xU.dir=xP.dir='ltr';
function fillInfo(){
  const d=pageData&&pageData.uid===myPid?pageData.info:null;infoReady=!!d;xBox.hidden=!d;if(!d)return;
  uS.textContent=L('اسم المستخدم','Username');pS.textContent=L('الموبايل','Mobile');bS.textContent=L('تاريخ الميلاد','Birthday');
  pcS.textContent=L('أظهر رقمي للناس','Show my number to others');bcS.textContent=L('أظهر تاريخ ميلادي للناس','Show my birthday to others');hsS.textContent=L('إخفاء «آخر ظهور»','Hide my «last seen»');
  xU.value=d.uname;xP.value=d.phone;xB.value=d.bday;xSP.checked=!!d.sp;xSB.checked=!!d.sb;xHS.checked=!!d.hs;
}
const pageFile=el('input'),avFile=el('input');for(const f of[pageFile,avFile]){f.type='file';f.accept='image/*';f.hidden=true;document.body.appendChild(f)}
function pageNote(t){const n=meDlg.querySelector('.pg-note');if(n)n.textContent=t;else sys(t)}
function askPage(u){if(live())ws.send(JSON.stringify({t:'ppage',uid:u}))}
function openPage(u){pageUid=u;pageTab=0;pageData=null;drawPage();if(!meDlg.open)meDlg.showModal();askPage(u)}
function gotPage(d){
  if(d.uid!==pageUid)return;
  pageData=d;gotProfile(d.p);if(meDlg.open)drawPage();
}
function age(b){const d=new Date(b+'T00:00:00'),n=new Date();let a=n.getFullYear()-d.getFullYear();if(n<new Date(n.getFullYear(),d.getMonth(),d.getDate()))a--;return d.toLocaleDateString(L('ar-EG-u-nu-latn','en-US'),{day:'numeric',month:'long',year:'numeric'})+' ('+a+L(' سنة)',' years old)')}
function pbtn(cls,ic,text,f){const b=el('button',cls);b.type='button';if(ic)b.append(icon(ic));b.append(el('span','',text));b.onclick=f;return b}
function editInfo(){if(!pageData){pageNote(L('لسه بيحمّل…','Still loading…'));return}openEdit()}
function drawPage(){
  const mine=pageUid===myPid,d=pageData,p=(d&&d.p)||profs.get(pageUid)||{uid:pageUid,nick:mine?nick:'…'};
  meDlg.textContent='';
  const top=el('div','mm-top'),back=pbtn('mm-back',null,'←',()=>meDlg.close());back.setAttribute('aria-label',L('رجوع','Back'));top.append(back);
  const hero=el('div','mm-hero'),a=el('span','pf-av pg-av');paint(a,p);const h=el('h3','',p.nick+(p.helper?' 🛡️':''));h.dir='auto';pageTheme();
  hero.append(a,h,el('p','',!d?(live()?'…':L('مفيش اتصال','Not connected')):d.online?L('متصل الآن','online'):d.hs?L('آخر ظهور مخفي','Last seen hidden'):d.seen?ago(d.seen):''));
  const acts=el('div','mm-acts');
  if(mine)acts.append(pbtn('','camera',L('تغيير الصورة','Set Photo'),()=>{avFile.value='';avFile.click()}),pbtn('','edit',L('تعديل البيانات','Edit Info'),editInfo),pbtn('','gear',L('الإعدادات','Settings'),()=>{location.href='settings.html'}));
  else acts.append(pbtn('','at',L('منشن','Mention'),()=>{meDlg.close();inp.value=(inp.value?inp.value.trimEnd()+' ':'')+'@'+p.nick+' ';inp.dispatchEvent(new Event('input'));inp.focus()}));
  if(!mine&&!p.bot&&d){
    acts.append(pbtn('',null,isFollowed(p.uid)?'🔕 '+L('إلغاء المتابعة','Unfollow'):'🔔 '+L('متابعة','Follow'),()=>{toggleFollow(p);drawPage()}),
      pbtn('',null,muted.has(p.uid)?'🔊 '+L('فك الكتم','Unmute'):'🙈 '+L('كتم عندي','Mute for me'),()=>{setMute(p.uid,!muted.has(p.uid));drawPage()}),
      pbtn('',null,blockedSet.has(p.uid)?'✅ '+L('فك الحظر','Unblock'):'🚫 '+L('حظر','Block'),()=>{if(live())ws.send(JSON.stringify({t:'block',uid:p.uid,on:!blockedSet.has(p.uid)}))}));
  }
  meDlg.append(top,hero,acts,el('p','pg-note'));
  const i=d&&d.info,rows=[];
  if(i){if(i.phone)rows.push([i.phone,L('الموبايل','Mobile'),i.sp===false]);if(i.uname)rows.push(['@'+i.uname,L('اسم المستخدم','Username')]);if(i.bday)rows.push([age(i.bday),L('تاريخ الميلاد','Birthday'),i.sb===false])}
  if(p.bio)rows.push([p.bio,L('نبذة','Bio')]);
  if(rows.length){const c=el('div','mm-card');for(const[v,k,priv]of rows){const r=el('div','pg-row'),b=el('b','',v);b.dir='auto';r.append(b,el('small','',k+(priv?' · 🔒 '+L('ليك بس','only you'):'')));c.append(r)}meDlg.append(c)}
  if(d&&d.na)meDlg.append(el('p','mm-empty',L('الصفحة دي غير متاحة','This page is not available')));
  else if(d){
    if(mine){const t=el('div','pg-tabs');[L('البوستات','Posts'),L('الأرشيف','Archived Posts')].forEach((n,k)=>t.append(pbtn(k===pageTab?'on':'',null,n,()=>{pageTab=k;drawPage()})));meDlg.append(t)}
    const list_=d.posts.filter(x=>!!x.arch===!!pageTab);
    if(!list_.length)meDlg.append(el('p','mm-empty',pageTab?L('الأرشيف فاضي','Nothing archived'):L('لسه مفيش بوستات…','No posts yet…')));
    const g=el('div','pg-grid');
    for(const x of list_){const f=el('figure'),im=el('img');im.src=x.img;im.alt=x.cap;f.append(im);if(x.cap){const c=el('figcaption','',x.cap);c.dir='auto';f.append(c)}
      const r=el('div','pg-pa');
      if(mine)r.append(pbtn('',null,x.arch?L('رجّعه','Restore'):L('أرشفة','Archive'),()=>{if(live())ws.send(JSON.stringify({t:'postarch',id:x.id,on:!x.arch}))}));
      r.prepend(pbtn(x.liked?'dg':'',null,(x.liked?'❤️ ':'🤍 ')+(x.likes||0),()=>{if(live())ws.send(JSON.stringify({t:'like',id:x.id}))}));im.onclick=()=>view(x.img,x.cap);
      if(mine||isAdmin)r.append(pbtn('dg',null,L('مسح','Delete'),()=>{if(confirm(L('تمسح البوست؟','Delete this post?'))&&live())ws.send(JSON.stringify({t:'postdel',id:x.id}))}));
      f.append(r);g.append(f)}
    meDlg.append(g);
    if(mine&&!pageTab)meDlg.append(pbtn('btn p pg-add',null,'📷 '+L('إضافة بوست','Add a post'),()=>{pageFile.value='';pageFile.click()}));
  }
  const nv=el('div','pg-nav');
  nv.append(pbtn('','bubble',L('الشات','Chats'),()=>meDlg.close()),pbtn('','users',L('الأعضاء','Contacts'),()=>{meDlg.close();openMembers()}),pbtn('','gear',L('الإعدادات','Settings'),()=>{location.href='settings.html'}),pbtn(mine?'on':'','user',L('ملفي','Profile'),()=>openPage(myPid)));
  meDlg.append(nv);
}
avFile.onchange=async()=>{const f=avFile.files[0];if(!f)return;try{const av=await shrink(f);if(!live())return pageNote(L('مفيش اتصال','Not connected'));const old=profs.get(myPid)||{};pending={nick,color};ws.send(JSON.stringify({t:'profile',nick,color,bio:old.bio||'',av}))}catch(_){pageNote(L(...PERR.bad_post))}};
// posts keep their shape; they are shrunk in the browser until they fit the server limit
async function shrinkPost(file){
  const url=URL.createObjectURL(file);
  try{const img=new Image();img.src=url;await img.decode();
    for(const[max,q]of[[720,.8],[640,.72],[560,.65],[480,.6],[360,.55]]){const k=Math.min(1,max/Math.max(img.naturalWidth,img.naturalHeight)),c=document.createElement('canvas');c.width=Math.max(1,Math.round(img.naturalWidth*k));c.height=Math.max(1,Math.round(img.naturalHeight*k));const x=c.getContext('2d');x.fillStyle='#fff';x.fillRect(0,0,c.width,c.height);x.drawImage(img,0,0,c.width,c.height);const out=c.toDataURL('image/jpeg',q);if(out.length<=80000)return out}
    throw new Error('too big');
  }finally{URL.revokeObjectURL(url)}
}
pageFile.onchange=async()=>{const f=pageFile.files[0];if(!f)return;try{const img=await shrinkPost(f),cap=prompt(L('تعليق على الصورة (اختياري)','Caption (optional)'),'');if(cap===null)return;if(!live())return pageNote(L('مفيش اتصال','Not connected'));ws.send(JSON.stringify({t:'post',img,cap}))}catch(_){pageNote(L(...PERR.bad_post))}};
// ---- full screen photo viewer ----
const viewer=document.body.appendChild(el('dialog','ch-view'));viewer.onclick=()=>viewer.close();
function view(src,cap){viewer.textContent='';const i=el('img');i.src=src;i.alt=cap||'';viewer.append(i);if(cap&&cap!=='📷')viewer.append(el('p','',cap));viewer.showModal()}
// ---- photos in the chat ----
const chatFile=document.body.appendChild(el('input'));chatFile.type='file';chatFile.accept='image/*';chatFile.hidden=true;
chatFile.onchange=async()=>{const f=chatFile.files[0];if(!f)return;try{const img=await shrinkPost(f),cap=inp.value.trim();if(!live())return sys(L('مفيش اتصال','Not connected'));ws.send(JSON.stringify({t:'msg',img,text:cap,reply:replyTo&&replyTo.id}));inp.value='';store.set('zc_draft','');setReply(null)}catch(_){sys(L(...PERR.bad_post))}};
// ---- polls (the owner creates them) ----
function newPoll(){const q=prompt(L('سؤال الاستطلاع','Poll question'));if(!q)return;const o=prompt(L('الاختيارات، بينها فاصلة','Options, separated by commas'));if(!o)return;const opts=o.split(/[,،]/).map(x=>x.trim()).filter(Boolean);if(opts.length<2)return sys(L('محتاج اختيارين على الأقل','At least two options'));if(live())ws.send(JSON.stringify({t:'pollnew',q,opts}))}
// ---- saved messages (kept on this device only) ----
const savedGet=()=>{try{const a=JSON.parse(store.get('zc_saved')||'[]');return Array.isArray(a)?a:[]}catch(_){return[]}};
const savedPut=a=>store.set('zc_saved',JSON.stringify(a.slice(0,100)));
function toggleSave(m){const a=savedGet(),i=a.findIndex(x=>x.id===m.id);if(i>=0){a.splice(i,1);sys(L('اتشالت من المحفوظات','Removed from saved'))}else{a.unshift({id:m.id,nick:m.nick,text:String(m.text).slice(0,500),ts:m.ts});sys(L('اتحفظت','Saved'))}savedPut(a)}
function openSaved(){const a=savedGet();openBox('🔖 '+L('الرسائل المحفوظة','Saved messages'),a.length?'':L('مفيش رسائل محفوظة. اضغط على أي رسالة واختار «حفظ».','Nothing saved yet. Tap a message and pick Save.'));
  for(const s of a){const r=row(s.nick+' · '+new Date(s.ts).toLocaleDateString(),s.text);
    r.append(pbtn('pf-btn',null,L('روح للرسالة','Go to message'),()=>{box.close();const t=list.querySelector('[data-id="'+CSS.escape(String(s.id))+'"]');if(t){t.scrollIntoView({block:'center',behavior:'smooth'});t.classList.add('flash');setTimeout(()=>t.classList.remove('flash'),1200)}else sys(L('الرسالة قديمة ومش محمّلة','That message is too old to show'))}),
      pbtn('pf-btn dg',null,L('شيل','Remove'),()=>{savedPut(savedGet().filter(x=>x.id!==s.id));r.remove()}))}}
// ---- translation of one message (the server asks the AI; the result is shown under the message) ----
function gotTr(d){const w=list.querySelector('[data-id="'+CSS.escape(String(d.id))+'"]');if(!w||typeof d.text!=='string')return;const root=messageContent(w);
  let x=root.querySelector('.ch-trx');if(!x){x=el('div','ch-trx');x.dir='auto';const tx=root.querySelector('.ch-tx');if(!tx)return;tx.after(x)}x.textContent='🌐 '+d.text}
// ---- «solved» mark on a question (owner, moderators, or the person who asked) ----
function markSolved(id){const w=list.querySelector('[data-id="'+CSS.escape(String(id))+'"]');if(!w)return;const on=solved.has(id);w.classList.toggle('solved',on);const root=messageContent(w);let s=root.querySelector('.ch-ok');
  if(on&&!s){s=el('span','ch-ok','✅ '+L('تم الحل','Solved'));root.querySelector('.ch-b').insertBefore(s,root.querySelector('.ch-tx'))}else if(!on&&s)s.remove();
  // v177: the asker confirms that the answer worked (or re-opens the question)
  let rt=root.querySelector('.ch-rate');if(rt)rt.remove();
  if(on){rt=el('span','ch-rate');const done=rated.get(id);
    if(w.dataset.uid===myPid){rt.append(el('small',null,done===1?'👍 '+L('أكدت إن المشكلة اتحلت','You confirmed it worked'):L('اتحلت مشكلتك؟','Did this solve it?')));
      if(done!==1)for(const[ic,ok]of[['👍',true],['👎',false]]){const b=el('button',null,ic);b.type='button';b.setAttribute('aria-label',ok?L('اتحلت','Solved'):L('لسه','Not yet'));b.onclick=e=>{e.stopPropagation();if(live())ws.send(JSON.stringify({t:'srate',id,ok}))};rt.appendChild(b)}}
    else if(done===1)rt.append(el('small',null,'👍 '+L('صاحب السؤال أكد الحل','The asker confirmed it')));
    if(rt.childNodes.length)root.querySelector('.ch-b').insertBefore(rt,root.querySelector('.ch-tx'))}
}
const rated=new Map();
// ---- stickers: a message that is only one emoji is drawn big ----
const STK_RE=/^(?:\p{Extended_Pictographic}\uFE0F?(?:\u200D\p{Extended_Pictographic}\uFE0F?)*)$/u;
// ---- swipe a message sideways to reply ----
{let w=null,x=0,y=0,dx=0;
list.addEventListener('touchstart',e=>{w=e.target.closest('.ch-m');x=e.touches[0].clientX;y=e.touches[0].clientY;dx=0},{passive:true});
list.addEventListener('touchmove',e=>{if(!w)return;const a=e.touches[0].clientX-x;if(Math.abs(e.touches[0].clientY-y)>Math.abs(a)){if(!dx)w=null;return}dx=Math.max(-70,Math.min(70,a));w.style.transform='translateX('+dx+'px)'},{passive:true});
const end=()=>{if(!w)return;w.style.transform='';if(Math.abs(dx)>50){const m=msgs.get(+w.dataset.id);if(m){if(dx>0)setReply(m);else toggleSave(m)}}w=null};
list.addEventListener('touchend',end);list.addEventListener('touchcancel',end)}
drawBg();
// ---- a simple list window (top members, solutions, pending items) ----
const box=document.body.appendChild(el('dialog','ch-dlg pf'));
function openBox(title,empty){box.textContent='';box.append(el('h3','',title),el('div','ch-found'),pbtn('pf-btn',null,L('قفل','Close'),()=>box.close()));if(empty)box.children[1].append(el('p','muted',empty));if(!box.open)box.showModal()}
function row(h,t){const r=el('div','ch-hit'),a=el('b','',h),s=el('span','',t);a.dir=s.dir='auto';r.append(a,s);box.querySelector('.ch-found').append(r);return r}
function pendItem(d){const r=row(d.nick+(d.kind==='post'?' · '+L('بوست','post'):''),d.text);const x=el(d.voice?'audio':'img',d.voice?'ch-aud':'ch-img');x.src=d.media;if(d.voice)x.controls=true;r.append(x);for(const[ok,l]of[[true,L('موافق','Approve')],[false,L('رفض','Reject')]])r.append(pbtn('pf-btn'+(ok?'':' dg'),null,l,()=>{if(live()){ws.send(JSON.stringify({t:'pendok',id:d.id,ok}));r.remove()}}))}
// ---- voice messages (up to 25 seconds; needs https and the microphone permission) ----
let rec=null;
async function record(){
  if(rec){rec.stop();return}
  if(!live())return sys(L('مفيش اتصال','Not connected'));
  if(store.get('zc_rules')!==RULES_V)return rulesDlg.showModal();
  let stream;try{stream=await navigator.mediaDevices.getUserMedia({audio:true})}catch(_){return sys(L('المايك مش متاح','The microphone is not available'))}
  const parts=[],r=new MediaRecorder(stream,{audioBitsPerSecond:16000});let cancel=false;rec=r;
  const bar=el('div','ch-rec');bar.append(el('span','','🔴 '+L('بيسجل…','Recording…')),pbtn('pf-btn',null,L('إرسال','Send'),()=>r.stop()),pbtn('pf-btn dg',null,L('إلغاء','Cancel'),()=>{cancel=true;r.stop()}));$('chat').insertBefore(bar,$('form'));
  const stop=setTimeout(()=>{if(r.state!=='inactive')r.stop()},25000);
  r.ondataavailable=e=>parts.push(e.data);
  r.onstop=()=>{clearTimeout(stop);bar.remove();rec=null;stream.getTracks().forEach(t=>t.stop());if(cancel)return;const f=new FileReader();f.onload=()=>{const aud=String(f.result);if(aud.length>80000||!live())return sys(L('التسجيل ماتبعتش','The recording was not sent'));ws.send(JSON.stringify({t:'msg',aud,reply:replyTo&&replyTo.id}));setReply(null)};f.readAsDataURL(new Blob(parts,{type:r.mimeType}))};
  r.start();
}
try{const g=JSON.parse(store.get('zc_group')||'null');if(g)drawGroup(g)}catch(_){}
if(nick)connect();else askName();

// v175: font size, empty state, connection toasts
const FS=[1,1.12,1.25];let fsI=Math.min(FS.length-1,Math.max(0,+store.get('zc_fs')||0));
function applyFs(){$('chat').style.setProperty('--zfs',String(FS[fsI]))}
applyFs();cnt();
list.dataset.empty=L('مفيش رسائل لسه، ابدأ أنت 👋','No messages yet, say hi 👋');
addEventListener('offline',()=>toast(L('انقطع الاتصال بالنت','You are offline')));
addEventListener('online',()=>toast(L('رجع الاتصال','Back online')));

// v176: reduce motion, shortcuts
let rmOn=store.get('zc_rm')==='1';function applyRm(){$('chat').classList.toggle('rm',rmOn)}applyRm();
addEventListener('keydown',e=>{
  if(e.key!=='?'||e.ctrlKey||e.metaKey||e.altKey)return;const t=e.target;if(t&&(/^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName)||t.isContentEditable))return;
  if(document.querySelector('dialog[open]'))return;e.preventDefault();
  openBox('⌨️ '+L('اختصارات','Shortcuts'),'');
  for(const[k,v]of [['/ أو Ctrl+K',L('بحث','Search')],['Enter',L('إرسال','Send')],['Shift+Enter',L('سطر جديد','New line')],['↑',L('تعديل آخر رسالة ليك (والخانة فاضية)','Edit your last message (empty box)')],['Esc',L('إلغاء الرد أو التعديل','Cancel reply or edit')],['s/old/new',L('تعديل سريع لآخر رسالة','Quick-fix your last message')],['?',L('الشاشة دي','This list')]])row(k,v)
});
inp.addEventListener('keydown',e=>{
  if(e.key!=='ArrowUp'||inp.value||editing||e.isComposing)return;
  let own=null;for(const x of msgs.values())if(x.uid===myPid&&Date.now()-x.ts<12e4&&typeof x.text==='string'&&!x.img&&!x.poll&&(!own||x.ts>own.ts))own=x;
  if(own){e.preventDefault();startEdit(own)}
});

// v179: reading mode hides the composer
let rdOn=store.get('zc_rd')==='1';function applyRd(){$('chat').classList.toggle('rd',rdOn)}applyRd();
})();
