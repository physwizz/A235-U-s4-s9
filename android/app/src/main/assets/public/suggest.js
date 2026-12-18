// suggestions box: the Worker link comes from config.js
const SUGGEST_URL=self.ZEST_CFG.API;
(function(){
const w=document.querySelector('footer .wrap');if(!w)return;
const f=document.createElement('form');f.className='suggest';
f.innerHTML=`<h3>Have a suggestion?</h3><label><span>Your name (optional)</span><input class="field" name="name" maxlength="60"></label><label><span>Your suggestion</span><textarea class="field" name="text" rows="4" minlength="3" maxlength="1000" required></textarea></label><input name="website" tabindex="-1" autocomplete="off" hidden><button class="btn p">Send</button><p role="status"><span data-s="ok" hidden>Sent. Thank you!</span><span data-s="queued" hidden>Saved. It will be sent when you are back online.</span><span data-s="wait" hidden>Too many suggestions right now. Please try again a bit later.</span><span data-s="err" hidden>Could not send. Try again later.</span></p>`;
// optional Turnstile: only when config.js has a site key (the widget adds its own hidden "cf-turnstile-response" field to the form)
const TSK=self.ZEST_CFG.TURNSTILE_SITEKEY;
if(TSK){
  const d=document.createElement('div');d.className='cf-turnstile';d.dataset.sitekey=TSK;f.insertBefore(d,f.querySelector('button'));
  const sc=document.createElement('script');sc.src='https://challenges.cloudflare.com/turnstile/v0/api.js';sc.async=true;sc.defer=true;document.head.appendChild(sc);
}
const resetCaptcha=()=>{try{window.turnstile&&window.turnstile.reset()}catch(_){}};
w.prepend(f);
// leaving the page with a suggestion typed but not sent asks first (the listener exists only while there is unsent text,
// so it never blocks the back/forward cache otherwise)
const ta=f.querySelector('textarea');
const warn=e=>{e.preventDefault();e.returnValue=''};
const sync=()=>{if(ta.value.trim())addEventListener('beforeunload',warn);else removeEventListener('beforeunload',warn)};
ta.addEventListener('input',sync);f.addEventListener('reset',()=>setTimeout(sync));
const show=k=>f.querySelectorAll('[data-s]').forEach(x=>x.hidden=x.dataset.s!==k);
f.addEventListener('submit',async e=>{
  e.preventDefault();show();const b=f.querySelector('button');b.disabled=true;
  try{
    if(!SUGGEST_URL)throw 0;
    const r=await fetch(SUGGEST_URL,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(Object.fromEntries(new FormData(f)))});
    // 429 = too many suggestions (rate limit): keep the text so it can be sent again later, and say so
    if(r.status===429){show('wait');b.disabled=false;resetCaptcha();return}
    if(!r.ok)throw 0;f.reset();resetCaptcha();show('ok');
  }catch(x){
    // offline (or the network failed): keep it in IndexedDB; Background Sync (sw.js) or the "online" event sends it later
    const body=Object.fromEntries(new FormData(f));
    if(window.ZQ&&(navigator.onLine===false||x instanceof TypeError)){
      try{await ZQ.add(body);f.reset();show('queued');
        navigator.serviceWorker&&navigator.serviceWorker.ready.then(reg=>reg.sync&&reg.sync.register('zest-suggest')).catch(()=>{});
      }catch(_){show('err')}
    }else{show('err');resetCaptcha()}
  }
  b.disabled=false;
});
// no Background Sync (Safari, Firefox) or the tab is still open: send the queue when the connection returns
addEventListener('online',()=>{if(window.ZQ&&SUGGEST_URL)ZQ.flush(SUGGEST_URL).then(n=>n&&show('ok')).catch(()=>{})});
})();
