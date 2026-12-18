// Visual + accessibility smoke check for the Admin Panel (light/dark x desktop/mobile) with a MOCKED API.
// No network to production, no real credentials. Needs Playwright (npm i -D playwright && npx playwright install chromium)
// and a local static server:   python3 -m http.server 8123   (from the repo root)
//   node tools/admin-visual-audit.mjs http://localhost:8123/admin.html out home,releases,security
// Screenshots go to /tmp/shots/<tag>-<theme>-<device>-<tab>.png. Prints heuristic findings
// (missing accessible names, tiny targets, text contrast < WCAG AA). Contrast on gradient backgrounds can be a false positive.
import { mkdirSync } from 'node:fs'; mkdirSync('/tmp/shots',{recursive:true});
import { chromium } from 'playwright';
const base=process.argv[2]||'http://localhost:8123/admin.html', tag=process.argv[3]||'p';
const tabs=(process.argv[4]||'home,releases,tools,security,analytics').split(',');
const b=await chromium.launch(); const errs=new Set(); const audit=new Set();
for (const [scheme,w,h,name] of [['dark',1280,900,'dark-desktop'],['light',1280,900,'light-desktop'],['dark',390,844,'dark-mobile'],['light',390,844,'light-mobile']]) {
  const ctx=await b.newContext({colorScheme:scheme,viewport:{width:w,height:h}});
  await ctx.addInitScript(t=>{try{sessionStorage.setItem('zadm','zs_demo');localStorage.setItem('ztheme',t)}catch(e){}},scheme);
  await ctx.route(/workers\.dev/,r=>{const u=r.request().url();
    const body=/admin\/session/.test(u)?'{"token":"zs_demo"}':/admin\/releases/.test(u)?'{"releases":[{"name":"Zest 1.0 (A235F)","info":"Stable","dl":1234,"date":"2026-12-01"},{"name":"Zest 0.9","info":"Beta","dl":310,"date":"2026-11-10"}],"subs":42,"tg":true}':/roms|releases/.test(u)?'[]':/sugg|audit|sessions|list/.test(u)?'[]':'{}';
    r.fulfill({status:200,contentType:'application/json',headers:{'access-control-allow-origin':'*'},body})});
  const p=await ctx.newPage();
  p.on('console',m=>{if(m.type()==='error'&&!/workers\.dev|Failed to load resource/.test(m.text()))errs.add(name+': '+m.text().slice(0,200))});
  p.on('pageerror',e=>errs.add(name+' PAGEERR: '+e.message.slice(0,200)));
  await p.goto(base,{waitUntil:'load'}); await p.waitForTimeout(800);
  await p.waitForTimeout(800); if(await p.isVisible('#pw')){await p.fill('#pw','demo'); await p.click('#go'); await p.waitForTimeout(1200);}
  for(const t of tabs){ await p.evaluate(t=>location.hash=t,t); await p.waitForTimeout(500);
    if(name.endsWith('desktop')){const r=await p.evaluate(()=>{
      const out=[];const vis=e=>{const r=e.getBoundingClientRect(),cs=getComputedStyle(e);return r.width>0&&r.height>0&&cs.visibility!=='hidden'&&cs.display!=='none'&&!e.closest('[hidden]')};
      const lum=c=>{const [r,g,b]=c.map(v=>{v/=255;return v<=.03928?v/12.92:((v+.055)/1.055)**2.4});return .2126*r+.7152*g+.0722*b};
      const parse=s=>{const m=s.match(/rgba?\(([^)]+)\)/);if(!m)return null;const a=m[1].split(/[ ,\/]+/).map(Number);return {c:a.slice(0,3),a:a[3]===undefined?1:a[3]}};
      const bgOf=e=>{let x=e;const stack=[];while(x){const c=parse(getComputedStyle(x).backgroundColor);if(c&&c.a>0){stack.push(c);if(c.a>=.98)break}x=x.parentElement}
        let base=getComputedStyle(document.documentElement).colorScheme==='dark'?[5,8,20]:[255,255,255];if(!stack.length||stack[stack.length-1].a<.98){}else{base=stack.pop().c}
        let cur=base;for(const l of stack.reverse()){cur=cur.map((v,i)=>v*(1-l.a)+l.c[i]*l.a)}return cur};
      document.querySelectorAll('button,a[href],input,select,textarea,[role=tab]').forEach(e=>{if(!vis(e))return;
        const n=(e.getAttribute('aria-label')||e.getAttribute('aria-labelledby')||e.textContent||e.title||e.placeholder||'').trim()||(e.id&&document.querySelector('label[for="'+e.id+'"]'))||e.closest('label');
        if(!n)out.push('NO-NAME '+e.tagName+'#'+e.id+'.'+e.className);
        const rr=e.getBoundingClientRect();if(['BUTTON','A'].includes(e.tagName)&&(rr.height<24||rr.width<24))out.push('SMALL-TARGET '+e.tagName+'#'+e.id+' '+Math.round(rr.width)+'x'+Math.round(rr.height))});
      document.querySelectorAll('img:not([alt])').forEach(e=>vis(e)&&out.push('IMG-NO-ALT '+e.src.slice(-30)));
      const seen=new Set();
      document.querySelectorAll('p,span,small,label,h1,h2,h3,b,em,button,a,td,th,li,div').forEach(e=>{
        if(!vis(e)||!e.childNodes.length||![...e.childNodes].some(n=>n.nodeType===3&&n.textContent.trim()))return;
        const cs=getComputedStyle(e);const f=parse(cs.color);if(!f)return;const bg=bgOf(e);
        const fg=f.c.map((v,i)=>v*f.a+bg[i]*(1-f.a));const L1=lum(fg),L2=lum(bg);const cr=(Math.max(L1,L2)+.05)/(Math.min(L1,L2)+.05);
        const size=parseFloat(cs.fontSize),bold=+cs.fontWeight>=700;const need=(size>=24||(size>=18.66&&bold))?3:4.5;
        if(cr<need){const k=e.tagName+'.'+e.className+' '+cr.toFixed(2);if(!seen.has(k)){seen.add(k);out.push('CONTRAST '+cr.toFixed(2)+'<'+need+' '+e.tagName+'.'+(e.className||'')+' "'+e.textContent.trim().slice(0,24)+'"')}}});
      const tabs=document.querySelectorAll('[role=tab]');if(tabs.length&&![...tabs].some(t=>t.hasAttribute('aria-selected')))out.push('TABS-NO-aria-selected');
      return out});
      for(const x of r)audit.add(scheme+'/'+t+': '+x)}
    await p.screenshot({path:`/tmp/shots/${tag}-${name}-${t}.png`}); }
  await ctx.close();
}
console.log('AUDIT\n'+[...audit].join('\n'));console.log([...errs].join('\n')||'no console errors');
await b.close();
