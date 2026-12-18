// admin: same saved look as the public site (light / dark / auto), read from the same localStorage keys
(function(){
let t='dark';try{t=localStorage.getItem('ztheme')||'dark'}catch(e){}
const m2=matchMedia('(prefers-color-scheme: light)');
function theme(){
  const r=document.documentElement,s=t==='auto'?(m2.matches?'light':'dark'):t;
  r.dataset.theme=s;r.style.colorScheme=s;
  const m=document.querySelector('meta[name="color-scheme"]');if(m)m.content=s;
  document.querySelectorAll('[data-mode]').forEach(b=>{const on=b.dataset.mode===t;b.classList.toggle('on',on);b.setAttribute('aria-pressed',on)});
}
document.querySelectorAll('[data-mode]').forEach(b=>b.addEventListener('click',()=>{t=b.dataset.mode;try{localStorage.setItem('ztheme',t)}catch(e){}theme()}));
theme();m2.addEventListener('change',theme);
// full screen switch (same behaviour as the settings page)
const fs=document.getElementById('fsbtn'),el=document.documentElement;
if(fs&&el.requestFullscreen&&document.fullscreenEnabled){
  fs.hidden=false;let on=false;try{on=localStorage.getItem('zfull')==='on'}catch(e){}
  const draw=()=>fs.setAttribute('aria-checked',on);draw();
  fs.addEventListener('click',()=>{on=!on;try{localStorage.setItem('zfull',on?'on':'off')}catch(e){}draw();
    if(on)el.requestFullscreen({navigationUI:'hide'}).catch(()=>{});else if(document.fullscreenElement)document.exitFullscreen()});
}
})();
