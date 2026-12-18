// push alerts for new ROM versions (needs the Worker: /push/key and /push/sub)
(function(){
const ctrls=[...document.querySelectorAll('[data-notify]')];
if(!ctrls.length||typeof SUGGEST_URL==='undefined'||!SUGGEST_URL)return;
const ios=/iP(hone|ad|od)/.test(navigator.userAgent)&&!navigator.standalone&&!matchMedia('(display-mode: standalone)').matches;
const canPush='serviceWorker' in navigator&&'PushManager' in window&&'Notification' in window;
if(!canPush&&!ios)return;                       // nothing we can do on this browser
const T={
 en:['Notify me about new versions','Alerts are on. Tap to turn off.','On iPhone: tap Share, then “Add to Home Screen”, open the site from there and try again.','Notifications are blocked. Allow them in your browser’s site settings.','Could not turn on alerts. Try again later.','New version alerts'],
 ar:['نبّهني بالإصدارات الجديدة','التنبيهات شغالة. اضغط لإيقافها.','على الآيفون: اضغط مشاركة ثم «إضافة إلى الشاشة الرئيسية»، افتح الموقع منها وجرّب تاني.','الإشعارات محظورة. اسمح بيها من إعدادات الموقع في المتصفح.','تعذر تشغيل التنبيهات. جرّب لاحقًا.','تنبيهات الإصدارات الجديدة'],
 id:['Beri tahu saya versi baru','Peringatan aktif. Ketuk untuk mematikan.','Di iPhone: ketuk Bagikan, lalu “Tambah ke Layar Utama”, buka situs dari sana dan coba lagi.','Notifikasi diblokir. Izinkan di pengaturan situs browser.','Gagal mengaktifkan peringatan. Coba lagi nanti.','Peringatan versi baru'],
 fa:['از نسخه‌های جدید خبرم کن','هشدار روشن است. برای خاموش کردن بزنید.','در آیفون: Share و سپس «Add to Home Screen» را بزنید، سایت را از آنجا باز کنید و دوباره تلاش کنید.','اعلان‌ها مسدود است. در تنظیمات سایت مرورگر اجازه دهید.','روشن کردن هشدار ممکن نشد. بعداً تلاش کنید.','هشدار نسخه جدید']};
const t=()=>T[document.documentElement.lang]||T.en;
const b64=s=>{s=s.replace(/-/g,'+').replace(/_/g,'/');const r=atob(s+'='.repeat((4-s.length%4)%4));return Uint8Array.from(r,c=>c.charCodeAt(0))};
let msg=null;
const say=(c,text)=>{
  if(!msg){msg=document.createElement('p');msg.className='nmsg';msg.setAttribute('role','status')}
  msg.textContent=text||'';
  const host=c.closest('.set-card')||c.parentElement;if(host&&msg.parentElement!==host.parentElement)host.after(msg);
};
const draw=on=>ctrls.forEach(c=>{
  c.hidden=false;c.setAttribute('aria-checked',on);
  const lab=c.querySelector('[data-nlabel]')||c.querySelector('span');
  if(lab)lab.textContent=c.dataset.notify==='row'?t()[5]:(on?'🔔 '+t()[1]:'🔔 '+t()[0]);
});
let on=false;
const current=async()=>{try{const reg=await navigator.serviceWorker.ready;return await reg.pushManager.getSubscription()}catch(e){return null}};
// the phone chosen in the ROM list (roms.js); '' = every build
const dev=()=>{try{const v=(localStorage.getItem('zdevice')||'').toUpperCase().replace(/^SM-/,'');return /^[A-Z]\d{3}[A-Z]?$/.test(v)?v:''}catch(e){return ''}};
const post=(path,body)=>fetch(new URL(path,SUGGEST_URL),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
async function enable(c){
  if(!canPush){say(c,t()[2]);return}
  if(Notification.permission==='denied'){say(c,t()[3]);return}
  const p=await Notification.requestPermission();
  if(p!=='granted'){say(c,t()[3]);return}
  const k=await (await fetch(new URL('push/key',SUGGEST_URL))).json();
  const reg=await navigator.serviceWorker.ready;
  const sub=await reg.pushManager.subscribe({userVisibleOnly:true,applicationServerKey:b64(k.key)});
  const r=await post('push/sub',{...sub.toJSON(),device:dev()});if(!r.ok){await sub.unsubscribe();throw 0}
  on=true;say(c,'');
}
async function disable(){
  const s=await current();
  if(s){try{await post('push/unsub',{endpoint:s.endpoint})}catch(e){}await s.unsubscribe()}
  on=false;
}
ctrls.forEach(c=>c.addEventListener('click',async()=>{
  c.disabled=true;
  try{on?await disable():await enable(c)}catch(e){say(c,t()[4])}
  c.disabled=false;draw(on);
}));
// phone changed while alerts are on: tell the Worker (same subscription, new device)
document.addEventListener('zdevice',async()=>{if(!on)return;const s=await current();if(s)try{await post('push/sub',{...s.toJSON(),device:dev()})}catch(e){}});
draw(false);
if(canPush)current().then(s=>{on=!!s;draw(on)});
new MutationObserver(()=>draw(on)).observe(document.documentElement,{attributes:true,attributeFilter:['lang']});
})();
