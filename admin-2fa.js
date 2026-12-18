// Two-step verification card (owner only): turn the authenticator-app code on / off for the password login.
(function(){
const API=self.ZEST_CFG.API;
const $=id=>document.getElementById(id);
const el=(t,x,c)=>{const e=document.createElement(t);if(x!=null)e.textContent=x;if(c)e.className=c;return e};
async function api(path,method='GET',body){
  const t=sessionStorage.getItem('zadm');if(!t)throw zerr('login_first');
  const r=await fetch(new URL(path,API),{method,headers:{'Content-Type':'application/json',Authorization:'Bearer '+t},body:body&&JSON.stringify(body)});
  const j=await r.json().catch(()=>({}));
  if(r.status===401&&j.error==='bad_otp')throw zerr('bad_otp');
  if(r.status===429)throw zerr('too_many');
  if(!r.ok)throw zerr('err_status',{s:r.status});
  return j;
}
const tel=(tag,key,cls)=>zbind(el(tag,null,cls),()=>zt(key));
const card=el('div',null,'card');card.dataset.admin='';
const state=el('p',null,'muted'),box=el('div'),bcBox=el('div'),bcPre=el('pre',null,'tfa-bc'),bcNew=zbind(el('button',null,'btn sm'),()=>zt('tfa_bc_new')),code=el('input',null,'field'),secret=el('code'),
      start=zbind(el('button',null,'btn sm'),()=>'🔐 '+zt('tfa_start')),
      ok=zbind(el('button',null,'btn sm p'),()=>zt('tfa_confirm')),
      off=zbind(el('button',null,'btn sm danger'),()=>zt('tfa_disable'));
[start,ok,off,bcNew].forEach(b=>b.type='button');
bcPre.dir='ltr';bcPre.style.userSelect='all';bcBox.hidden=true;bcBox.append(tel('p','tfa_bc_h','muted'),bcPre);
code.maxLength=12;code.dir='ltr';code.autocomplete='one-time-code';
zbind(code,()=>zt('tfa_code'),'placeholder');
secret.dir='ltr';secret.className='tfa-key';
box.hidden=true;
const lab=el('p',null,'muted');zbind(lab,()=>zt('tfa_secret'));
box.append(lab,secret,code,ok);
const last=el('p',null,'muted');
card.append(tel('h2','tfa_h'),last,tel('p','tfa_p','muted'),state,start,off,bcNew,box,bcBox);
const say=(t,e)=>window.zsay(t,e);
let enabled=false;
function draw(){
  zbind(state,()=>zt(enabled?'tfa_on':'tfa_off'));
  start.hidden=enabled;off.hidden=!enabled;bcNew.hidden=!enabled;
  if(enabled)box.hidden=true;else bcBox.hidden=true;
  code.value='';
}
// last successful and last failed admin login (country + time)
async function showLast(){
  try{
    const j=await api('admin/last-login'),f=x=>x?new Date(x.t).toLocaleString(document.documentElement.lang||'en')+' ('+x.cc+')':zt('never');
    zbind(last,()=>zt('last_login',{ok:f(j.ok),fail:f(j.fail)}));last.hidden=false;
  }catch(e){last.hidden=true}
}
async function refresh(){try{enabled=(await api('admin/2fa')).enabled}catch(e){enabled=false}draw();showLast()}
let mode='on'; // 'on' = confirming a new setup, 'off' = asking for a code to turn it off
start.onclick=async()=>{try{const r=await api('admin/2fa/setup','POST');mode='on';lab.hidden=secret.hidden=false;secret.textContent=r.secret;box.hidden=false;code.focus()}catch(e){say(zmsg(e),true)}};
bcNew.onclick=()=>{mode='bc';lab.hidden=secret.hidden=true;box.hidden=false;code.focus()};
const showCodes=r=>{if(r&&r.backup_codes){bcPre.textContent=r.backup_codes.join('\n');bcBox.hidden=false}};
off.onclick=()=>{mode='off';lab.hidden=secret.hidden=true;box.hidden=false;code.focus()};
ok.onclick=async()=>{
  try{
    if(mode==='on'){showCodes(await api('admin/2fa/enable','POST',{code:code.value}));enabled=true;say(()=>zt('tfa_done'))}
    else if(mode==='bc'){showCodes(await api('admin/2fa/backup-codes','POST',{code:code.value}));box.hidden=true;code.value='';return}
    else{await api('admin/2fa/disable','POST',{code:code.value});enabled=false;say(()=>zt('tfa_gone'))}
    const keep=bcBox.hidden;draw();if(mode==='on'&&!keep)bcBox.hidden=false;
  }catch(e){say(zmsg(e),true)}
};
$('sec-site').append(card);
document.addEventListener('zadm:in',()=>{if(!document.body.classList.contains('editor'))refresh()});
$('out').addEventListener('click',()=>{enabled=false;box.hidden=true;draw()});
})();
