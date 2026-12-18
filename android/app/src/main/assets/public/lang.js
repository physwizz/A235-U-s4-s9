(function(){
// dictionaries live in i18n/<code>.json and load only for the chosen language
// Language allowlist: (en|ar|de|es|fa|hi|id|pt|vi)
const D={},P={},LANGS=['en','ar','de','es','fa','hi','id','pt','vi'];
const valid=c=>LANGS.includes(c);
const load=c=>{if(c==='en'||D[c])return Promise.resolve();if(P[c])return P[c];P[c]=fetch('i18n/'+c+'.json?v=223').then(r=>r.ok?r.json():{}).catch(()=>({})).then(j=>{D[c]=j;delete P[c]});return P[c]};
let l='en';try{const saved=localStorage.getItem('zlang');if(valid(saved))l=saved;else localStorage.removeItem('zlang')}catch(e){}
// a link like page.html?lang=ar opens the site in that language (and remembers it)
try{const q=new URLSearchParams(location.search).get('lang');if(q&&valid(q)){l=q;try{localStorage.setItem('zlang',q)}catch(e){}}}catch(e){}
// zt('English text') -> the text in the chosen language (for scripts that build their own DOM, e.g. roms.js); English when there is none
self.zt=k=>(D[l]&&D[l][k])||k;
const nodes=[],w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);
while(w.nextNode()){const n=w.currentNode;nodes.push([n,n.nodeValue])}
const phs=[...document.querySelectorAll('[placeholder]')].map(e=>[e,e.getAttribute('placeholder')]);
const als=[...document.querySelectorAll('[aria-label]')].map(e=>{const o=e.getAttribute('aria-label');return{e,o,last:o}});
function apply(){
  document.documentElement.lang=l;document.documentElement.dir=l==='ar'||l==='fa'?'rtl':'ltr';
  nodes.forEach(([n,o])=>{const k=o.replace(/\s+/g,' ').trim(),t=D[l]&&D[l][k];n.nodeValue=t?o.match(/^\s*/)[0]+t+o.match(/\s*$/)[0]:o});
  phs.forEach(([e,o])=>{const t=D[l]&&D[l][o.replace(/\s+/g,' ').trim()];e.setAttribute('placeholder',t||o)});
  // aria-labels another script rewrote on its own (banner.js, fx.js...) are left alone
  als.forEach(a=>{if(a.e.getAttribute('aria-label')!==a.last)return;const t=D[l]&&D[l][a.o.replace(/\s+/g,' ').trim()];a.last=t||a.o;a.e.setAttribute('aria-label',a.last)});
  document.querySelectorAll('[data-lang]').forEach(b=>{const on=b.dataset.lang===l;b.classList.toggle('on',on);b.setAttribute('aria-pressed',on)});
  document.documentElement.classList.remove('zl-wait'); // text is in the right language now: show the page
  document.dispatchEvent(new Event('zlang')); // pages that build their own DOM (changelog.js) redraw in the new language
}
const rtl=()=>{document.documentElement.dir=l==='ar'||l==='fa'?'rtl':'ltr'};
document.querySelectorAll('[data-lang]').forEach(b=>b.addEventListener('click',()=>{const next=b.dataset.lang;if(!valid(next))return;l=next;try{localStorage.setItem('zlang',l)}catch(e){}rtl();load(l).then(()=>{if(l===next)apply()})}));
rtl();const initial=l;load(initial).then(()=>{if(l===initial)apply()});
let t='dark';try{t=localStorage.getItem('ztheme')||'dark'}catch(e){}
function theme(){
  const r=document.documentElement,m2=matchMedia('(prefers-color-scheme: light)'),s=t==='auto'?(m2.matches?'light':'dark'):t;r.dataset.theme=s;r.style.colorScheme=s;
  const tc=document.querySelector('meta[name="theme-color"]');if(tc)tc.content=s==='light'?'#f5f7ff':'#1a0a44'; // address bar matches the page
  const m=document.querySelector('meta[name="color-scheme"]');if(m)m.content=s;
  document.querySelectorAll('[data-mode]').forEach(b=>{const on=b.dataset.mode===t;b.classList.toggle('on',on);b.setAttribute('aria-pressed',on)});
}
document.querySelectorAll('[data-mode]').forEach(b=>b.addEventListener('click',()=>{t=b.dataset.mode;try{localStorage.setItem('ztheme',t)}catch(e){}theme()}));
theme();
matchMedia('(prefers-color-scheme: light)').addEventListener('change',theme);
})();
