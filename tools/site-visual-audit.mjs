// Visual + accessibility smoke check for the PUBLIC pages (light/dark x desktop/mobile), API mocked.
// Needs Playwright and a local server:  python3 -m http.server 8123   (from the repo root)
//   node tools/site-visual-audit.mjs http://localhost:8123 out index.html,download.html,settings.html
// Prints console errors, horizontal overflow, unnamed controls, tiny targets, images without alt, contrast < AA (heuristic).
import { mkdirSync } from 'node:fs'; mkdirSync('/tmp/shots',{recursive:true});
import { chromium } from 'playwright';
const base=process.argv[2]||'http://localhost:8123', tag=process.argv[3]||'site';
const pages=(process.argv[4]||'index.html').split(',');
const b=await chromium.launch(); const errs=new Set(), audit=new Set();
for(const [scheme,w,h,name] of [['dark',1280,800,'dark-desktop'],['light',1280,800,'light-desktop'],['dark',390,844,'dark-mobile'],['light',390,844,'light-mobile']]){
  const ctx=await b.newContext({colorScheme:scheme,viewport:{width:w,height:h}});
  await ctx.addInitScript(t=>{try{localStorage.setItem('ztheme',t)}catch(e){}},scheme);
  await ctx.route(/workers\.dev|googleapis|gstatic/,r=>r.fulfill({status:200,contentType:'application/json',headers:{'access-control-allow-origin':'*'},body:/roms|releases|latest/.test(r.request().url())?'[]':'{}'}));
  for(const pg of pages){
    const p=await ctx.newPage();
    p.on('console',m=>{if(m.type()==='error'&&!/workers\.dev|Failed to load resource|googleapis|gstatic/.test(m.text()))errs.add(`${name} ${pg}: ${m.text().slice(0,160)}`)});
    p.on('pageerror',e=>errs.add(`${name} ${pg} PAGEERR: ${e.message.slice(0,160)}`));
    await p.goto(`${base}/${pg}`,{waitUntil:'load'}).catch(e=>errs.add(`${pg}: ${e.message.slice(0,80)}`));
    await p.waitForTimeout(900);
    const r=await p.evaluate(()=>{const out=[];const vis=e=>{const r=e.getBoundingClientRect(),cs=getComputedStyle(e);return r.width>0&&r.height>0&&cs.visibility!=='hidden'&&cs.display!=='none'&&!e.closest('[hidden]')};
      if(document.documentElement.scrollWidth>innerWidth+2)out.push('H-OVERFLOW '+document.documentElement.scrollWidth+'>'+innerWidth);
      const lum=c=>{const [r,g,b]=c.map(v=>{v/=255;return v<=.03928?v/12.92:((v+.055)/1.055)**2.4});return .2126*r+.7152*g+.0722*b};
      const parse=s=>{const m=s.match(/rgba?\(([^)]+)\)/);if(!m)return null;const a=m[1].split(/[ ,\/]+/).map(Number);return{c:a.slice(0,3),a:a[3]===undefined?1:a[3]}};
      const bgOf=e=>{let x=e;const st=[];let grad=false;while(x){const cs=getComputedStyle(x);if(cs.backgroundImage&&cs.backgroundImage!=='none')grad=true;const c=parse(cs.backgroundColor);if(c&&c.a>0){st.push(c);if(c.a>=.98)break}x=x.parentElement}
        let base=getComputedStyle(document.documentElement).colorScheme==='dark'?[5,8,20]:[255,255,255];if(st.length&&st[st.length-1].a>=.98)base=st.pop().c;let cur=base;for(const l of st.reverse())cur=cur.map((v,i)=>v*(1-l.a)+l.c[i]*l.a);return{cur,grad}};
      document.querySelectorAll('button,a[href],input,select,textarea,[role=tab]').forEach(e=>{if(!vis(e))return;
        const n=(e.getAttribute('aria-label')||e.getAttribute('aria-labelledby')||e.textContent||e.title||e.placeholder||e.alt||'').trim()||(e.id&&document.querySelector('label[for="'+e.id+'"]'))||e.closest('label')||e.querySelector('img[alt]');
        if(!n)out.push('NO-NAME '+e.tagName+'#'+e.id+'.'+String(e.className).slice(0,30));
        const rr=e.getBoundingClientRect();if(['BUTTON','A'].includes(e.tagName)&&(rr.height<24||rr.width<24)&&e.textContent.trim().length<30)out.push('SMALL '+e.tagName+'#'+e.id+' '+Math.round(rr.width)+'x'+Math.round(rr.height)+' "'+e.textContent.trim().slice(0,12)+'"')});
      document.querySelectorAll('img:not([alt])').forEach(e=>vis(e)&&out.push('IMG-NO-ALT '+e.src.slice(-30)));
      const seen=new Set();document.querySelectorAll('p,span,small,label,h1,h2,h3,b,em,button,a,td,th,li,div').forEach(e=>{
        if(!vis(e)||![...e.childNodes].some(n=>n.nodeType===3&&n.textContent.trim()))return;const cs=getComputedStyle(e);const f=parse(cs.color);if(!f)return;const {cur:bg,grad}=bgOf(e);if(grad)return;
        const fg=f.c.map((v,i)=>v*f.a+bg[i]*(1-f.a));const L1=lum(fg),L2=lum(bg);const cr=(Math.max(L1,L2)+.05)/(Math.min(L1,L2)+.05);const size=parseFloat(cs.fontSize),bold=+cs.fontWeight>=700;const need=(size>=24||(size>=18.66&&bold))?3:4.5;
        if(cr<need){const k=e.tagName+e.className;if(!seen.has(k)){seen.add(k);out.push('CONTRAST '+cr.toFixed(2)+'<'+need+' '+e.tagName+'.'+String(e.className).slice(0,25)+' "'+e.textContent.trim().slice(0,22)+'"')}}});
      return out});
    for(const x of r)audit.add(`${scheme}/${name.split('-')[1]} ${pg}: ${x}`);
    await p.screenshot({path:`/tmp/shots/${tag}-${name}-${pg.replace('.html','')}.png`});await p.close();
  }
  await ctx.close();
}
console.log('AUDIT\n'+([...audit].join('\n')||'clean')+'\nERRORS\n'+([...errs].join('\n')||'none'));
await b.close();
