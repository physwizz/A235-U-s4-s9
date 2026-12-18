// Announcement banner (loaded by install.html).
// - Shows the newest ROM build from the Worker; if that can't be reached, a short Telegram note instead.
// - The X button hides it for good on this browser.
// - Preview it any time with  install.html?banner  (ignores an earlier dismissal).
// - Change ID below to show the banner again to people who already closed the old one.
(function(){
const ID='zb1';
const TXT={
 en:{msg:'New ROM builds are announced on Telegram.',join:'Join the channel',latest:'Latest build:',all:'See all versions',x:'Dismiss announcement',label:'Announcement'},
 ar:{msg:'تُعلَن إصدارات الروم الجديدة على تيليجرام.',join:'انضم إلى القناة',latest:'آخر إصدار:',all:'كل الإصدارات',x:'إغلاق الإعلان',label:'إعلان'},
 id:{msg:'Versi ROM baru diumumkan di Telegram.',join:'Gabung channel',latest:'Build terbaru:',all:'Lihat semua versi',x:'Tutup pengumuman',label:'Pengumuman'},
 fa:{msg:'نسخه‌های جدید رام در تلگرام اعلام می‌شوند.',join:'عضویت در کانال',latest:'آخرین نسخه:',all:'همهٔ نسخه‌ها',x:'بستن اعلان',label:'اطلاعیه'}
};
const TG='https://t.me/solstice081';

const force=new URLSearchParams(location.search).has('banner');
let seen=false;try{seen=localStorage.getItem('zbanner')===ID}catch(e){}
if(seen&&!force)return;

const main=document.querySelector('main'),nav=document.querySelector('nav');
if(!main&&!nav)return;

// styles (use the site's own color variables, so it follows the theme and accent color)
// (the banner's CSS lives in style.css under .zbn, so the strict CSP needs no inline <style>)

// markup (built with textContent only, so nothing from the network is ever treated as HTML)
const box=document.createElement('div'),wrap=document.createElement('div'),row=document.createElement('div'),
      p=document.createElement('p'),msg=document.createElement('span'),a=document.createElement('a'),
      x=document.createElement('button');
box.className='zbn';box.setAttribute('role','region');
wrap.className='wrap';row.className='zbn-in';
a.target='_blank';a.rel='noopener';a.href=TG;
x.type='button';x.className='zbn-x';x.textContent='✕';
p.append(msg,' ',a);row.append(p,x);wrap.appendChild(row);box.appendChild(wrap);
if(main)main.prepend(box);else nav.after(box);

let latest=null; // {name, info} once the Worker answers
const T=()=>TXT[(document.documentElement.lang||'en').slice(0,2)]||TXT.en;
function draw(){
  const t=T();
  box.setAttribute('aria-label',t.label);
  x.setAttribute('aria-label',t.x);
  if(latest){
    msg.textContent=t.latest+' '+latest.name+(latest.info?' — '+latest.info:'');
    a.textContent=t.all;a.href='supported.html';a.removeAttribute('target');
  }else{
    msg.textContent=t.msg;
    a.textContent=t.join;a.href=TG;a.target='_blank';
  }
}
draw();

// follow the language switcher (lang.js changes <html lang>)
new MutationObserver(draw).observe(document.documentElement,{attributes:true,attributeFilter:['lang']});

x.addEventListener('click',()=>{
  try{localStorage.setItem('zbanner',ID)}catch(e){}
  box.remove();
  if(main){main.focus({preventScroll:true})} // keep keyboard focus on the page instead of losing it
});

// newest build from the Worker (same endpoint the push notification uses); the Telegram text stays if this fails
if(typeof SUGGEST_URL==='string'&&SUGGEST_URL){
  const ctl=typeof AbortController==='function'?new AbortController():null;
  const timer=setTimeout(()=>ctl&&ctl.abort(),4000);
  fetch(new URL('latest',SUGGEST_URL),{cache:'no-store',signal:ctl?ctl.signal:undefined})
    .then(r=>r.ok?r.json():null)
    .then(v=>{
      if(v&&typeof v.name==='string'&&v.name){
        latest={name:v.name.slice(0,60),info:typeof v.info==='string'?v.info.slice(0,80):''};
        draw();
      }
    })
    .catch(()=>{})
    .finally(()=>clearTimeout(timer));
}
})();
