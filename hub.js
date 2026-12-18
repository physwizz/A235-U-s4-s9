  // ---------- Feature details ----------
  const R = r => `<div class="set${r.tap||r.go?' tap':''}"${r.go?` data-go="${r.go}"`:''}><div><b>${r.t}</b>${r.d?`<small>${r.d}</small>`:''}${r.v?`<em>${r.v}</em>`:''}</div>${
    r.sw!==undefined?`<label class="sw"><input type="checkbox" ${r.sw?'checked':''}><span></span></label>`:(r.c?'<span class="muted">›</span>':'')}</div>`;
  const G = (h, rows) => `${h?`<div class="grp">${h}</div>`:''}${rows.map(R).join('')}`;
  const card = html => `<div class="card">${html}</div>`;

  const camVals = ['Shootingmode','Capture resolution - BACK','Capture resolution - BACK SUPER','Capture resolution - BACK ULTRA_WIDE','Capture resolution - BACK MACRO','Capture resolution - FRONT','Capture resolution - FRONT SENSOR CROP','Recording resolution - BACK','Recording resolution - FRONT','Recording resolution - REPRESENTATIVE','Real Preview size','Filters/Beauty features','Live focus &amp; bokeh features','Photo features','Intelligent features','Video features','VDIS+Tracking AF','Pro/Pro video features','Panorama features','Slow Motion features','Hyperlapse features','Multi-camera features','Zoom features','VI features','Performance','Special Features','Special Features - Camera Settings','Special Features - Capture','Display cutout info','Temporary enable for QC'];

  const panels = {
    dynamic: ['Dynamic Island', () => `
      <div class="dhead"><h3>Dynamic Island</h3><div class="muted">Native ROM integration. Changes apply automatically.</div></div>
      ${card(R({t:'Enable Dynamic Island',d:'Turn off to restore the standard status bar.',sw:true}))}
      <div class="sp14"></div>
      ${card(G('Settings',[
        {t:'Display and motion',d:'Card header, waveform, haptics, timings',c:1,tap:1},
        {t:'Animation',d:'New smooth motion or the legacy one',c:1,tap:1},
        {t:'Island position and size',d:'Move and resize the island, set the camera hole',c:1,tap:1},
        {t:'Notification cards',d:'Banners, progress, codes, calls',c:1,tap:1},
        {t:'System events',d:'Charging, sound mode, Bluetooth, privacy',c:1,tap:1},
        {t:'Apps',d:'Blacklist · 0 apps',c:1,tap:1},
        {t:'Rules',d:'Delivery, ride and route cards, languages',c:1,tap:1}
      ]))}
      <div class="sp14"></div>
      ${card(G('About',[
        {t:'Version',d:'Dynamic Island 0.1.11-dev11 · native ROM'},
        {t:'Made by',d:'sampple-korea (github.com/sampple-korea/dynamicisland)',c:1}
      ]))}`],

    control: ['Control Center', () => `
      <div class="dhead"><h3>Control Center</h3></div>
      ${card(R({t:'Control Center',sw:true}))}
      <div class="sp14"></div>
      ${card(G('',[
        {t:'SF Pro Font',v:'Not Chosen',c:1,tap:1},
        {t:'Backdrop and Glass',v:'System Blur',c:1,tap:1},
        {t:'Control Apps',c:1,tap:1}
      ]))}
      <div class="sp14"></div>
      ${card(`<div class="grp">ANIMATION</div>${R({t:'iOS open animation',sw:false})}
        <p class="muted hn">On: as on the iPhone, the controls come in from the corner you pull from, row after row, follow your finger and settle with a slight bounce; closing plays it in reverse. Off: the simpler motion, the whole Control Center grows in at once. Applied at once.</p>`)}
      <div class="sp14"></div>
      ${card(`<div class="grp">LANGUAGE</div>
        <div class="seg" id="lang"><button>System</button><button>Русский</button><button class="on">English</button></div>
        <p class="muted hn">The words of the Control Center and of these settings. System follows the phone: Russian when the phone is in Russian, else English. Applied at once.</p>`)}
      <div class="sp14"></div>
      ${card(R({t:'About',v:'2.24',c:1,tap:1}))}`],

    anim: ['iOneUi Animations', () => `
      <div class="dhead"><h3>iOneUi Animations</h3></div>
      ${card(R({t:'Enable iOneUi Animations',d:'Master switch for all iOneUi launcher and unlock animations',sw:false}))}
      <div class="sp14"></div>
      ${card([
        {t:'Genie App Transition',d:'Fluid iOS-style Genie open and close deformation',sw:true},
        {t:'Unlock Icon Fly-In',d:'Staggered home screen icon fly-in on unlock',sw:true},
        {t:'App Unlock Zoom',d:'Smooth zoom-in transition when unlocking into an app',sw:true},
        {t:'Home Icon Animation',d:'Scale and motion curve for home screen icons during transitions',sw:true},
        {t:'Wallpaper Zoom Sync',d:'Synchronized wallpaper zoom during app open and close',sw:true},
        {t:'No-Target Close Animation',d:'Smooth fade and scale when closing apps without a home icon',sw:true},
        {t:'Frame Pacing &amp; Smoothness',d:'Adaptive frame pacing and spring coalescing',sw:true},
        {t:'Ba31k Spring Physics',d:'Alternative high-bounce spring physics preset',sw:false}
      ].map(R).join(''))}`],

    camera: ['Camera Feature', () => `
      <div class="dhead"><h3>Camera Feature</h3></div>
      ${card([
        {t:'Import camera-feature.xml',d:'Load a validated camera-feature.xml override for Samsung Camera.',tap:1},
        {t:'Export camera-feature.xml',d:'Save the active runtime camera-feature.xml to a file.',tap:1},
        {t:'Reset runtime override',d:'Return Samsung Camera to the ROM camera-feature.xml.',tap:1}
      ].map(R).join('') + `<div class="set"><div class="w100"><b>Search values</b><small>Filter by feature name, attribute, or value.</small><input class="field" id="camq" placeholder="Search…" aria-label="Search camera values"></div></div>`)}
      <div class="grp mt20">camera-feature.xml values</div>
      ${card(`<div class="scroll" id="camlist">${camVals.map(v=>R({t:v,d:'Open local name values',tap:1})).join('')}</div>`)}`],

    sysapps: ['System app manager', () => `
      <div class="dhead"><h3>System app manager</h3><div class="muted">Disable, enable, or uninstall system apps.</div></div>
      ${card(`<div class="set"><div class="w100"><b>Search system apps</b><small>Tap to filter by app name or package</small><input class="field" placeholder="App name or package" aria-label="Search system apps"></div></div>
        <div class="set tap" id="sysfilter"><div><b>Filter</b><small id="sysfv">All system apps (tap to switch)</small></div></div>`)}
      <div class="grp mt20">System apps (loading…)</div>`],

    hma: ['App privacy (HMA)', () => `
      <div class="dhead"><h3>App privacy (HMA)</h3></div>
      ${card(`<b class="mw">Protect selected apps</b><p class="muted hn2">Choose apps and presets, then enable protection. Restart protected apps after changes so cached results and process permissions refresh. Configuration applies to this Android user.</p>` + [
        {t:'Enable HMA protection',v:'Off',sw:false},
        {t:'App to spoof',d:'0 selected',tap:1},
        {t:'App to hide',d:'14 selected',tap:1},
        {t:'Prevent Play Store update',d:'0 selected',tap:1},
        {t:'Unknown Installed',d:'0 selected',tap:1}
      ].map(R).join(''))}
      ${card(G('Activity launch protection',[
        {t:'Block launches of hidden apps',v:'On',sw:true},
        {t:'Invert protection for selected apps',d:'0 selected',tap:1}
      ]))}
      <div class="sp14"></div>
      ${card(G('Presets',[{t:'Application presets',d:'0 selected',tap:1},{t:'Settings presets',d:'0 selected',tap:1}]))}
      <div class="sp14"></div>
      ${card(G('Compatibility and permissions',[{t:'Risky package protection',v:'On',sw:true},{t:'Restrict Zygote permissions',d:'0 selected',tap:1}]))}
      <div class="sp14"></div>
      ${card(G('Backup and restore',[
        {t:'Back up HMA config',d:'Export the current HMA configuration as an HMA-OSS style JSON file.',tap:1},
        {t:'Restore HMA config',d:'Import a UN1CA HMA backup or compatible HMA-OSS JSON file.',tap:1}
      ]))}`]
  };


  // ---------- main settings screens ----------
  const sel = `<select class="sel" aria-label="Launcher animation type"><option>HighEnd</option><option>Mass</option><option>LowEnd</option><option>LowestEnd</option></select>`;
  const screens = {
    ui: ['UI settings','main', () =>
      card(R({t:'Enable live blur effect',sw:false}) + `<div class="set"><div><b>Launcher animation type</b></div>${sel}</div>`) +
      card(R({t:'Force peak refresh rate',sw:true})) +
      card(R({t:'Play boot sound effect',sw:false}))],

    extra: ['Extra settings','main', () =>
      card([{t:'Allow application downgrade',sw:true},{t:'Disable low target SDK block',sw:true},{t:'Disable ASKS',sw:true}].map(R).join('')) +
      card([{t:'Allow secure screenshot',sw:true},{t:'Disable screen capture detection',sw:true}].map(R).join('')) +
      card(R({t:'Unlock higher FPS in games',sw:true}))],

    spoof: ['Spoof settings','main', () =>
      card([{t:'Spoof hardware attestation',v:'Valid keybox',sw:true},{t:'Import keybox XML file',tap:1},{t:'Delete keybox data',tap:1}].map(R).join('')) +
      card([{t:'Play Integrity Fix',v:'5 November 2026',sw:true},{t:'Update Play Integrity Fix',tap:1},{t:'Import custom PIF props from file',tap:1}].map(R).join('')) +
      card(R({t:'App privacy (HMA)',d:'App visibility, activity protection, settings presets and process permissions.',go:'hma'}))],

    exclusive: ['Zest Exclusive Feature','main', () =>
      card([
        {t:'Dynamic Island',d:'Appearance, animation, position, notifications, apps and rules.',go:'dynamic'},
        {t:'Control Center',d:'SF Pro font, backdrop &amp; liquid glass, motion, control apps and language.',go:'control'},
        {t:'iOS 27 Status Bar Icons',d:'Customize iOS-style status bar, battery, Wi-Fi, and signal icons.',sw:true},
        {t:'iOneUi Animations',d:'Configure Genie, app transition, wallpaper, and unlock animations.',go:'anim'},
        {t:'Camera Feature',d:'Edit Samsung Camera feature flags and values.',go:'camera'},
        {t:'Full Galaxy AI',d:'Enable or disable full Galaxy AI features (requires reboot).',sw:false},
        {t:'System app manager',d:'Disable, enable, or uninstall system apps.',go:'sysapps'}
      ].map(R).join(''))]
  };
  const parents = {hma:'spoof',dynamic:'exclusive',control:'exclusive',anim:'exclusive',camera:'exclusive',sysapps:'exclusive'};
  const titles = {main:'ProjectZesT Settings'};
  const app = document.getElementById('app');

  Object.entries(screens).forEach(([k,[title,parent,render]])=>{
    titles[k]=title; parents[k]=parent;
    const d=document.createElement('div');d.className='screen';d.id='s-'+k;d.innerHTML=render();app.appendChild(d);
  });
  Object.entries(panels).forEach(([k,[label,render]])=>{
    titles[k]=label;
    const d=document.createElement('div');d.className='screen';d.id='s-'+k;d.innerHTML=render();app.appendChild(d);
  });

  const back=document.getElementById('back'), power=document.getElementById('power'), atitle=document.getElementById('atitle');
  const pmenu=document.getElementById('pmenu');
  const closeMenu=()=>{pmenu.hidden=true;power.setAttribute('aria-expanded','false')};
  power.addEventListener('click',e=>{
    e.stopPropagation();
    const open=pmenu.hidden;pmenu.hidden=!open;power.setAttribute('aria-expanded',open);
    if(open){const f=pmenu.querySelector('button');if(f)f.focus()}
  });
  document.addEventListener('click',e=>{if(!pmenu.hidden&&!pmenu.contains(e.target))closeMenu()});
  document.addEventListener('keydown',e=>{if(e.key==='Escape'&&!pmenu.hidden){closeMenu();power.focus()}});
  // keyboard: arrows move through the reboot menu, Tab leaves it
  pmenu.addEventListener('keydown',e=>{
    const items=[...pmenu.querySelectorAll('button')],i=items.indexOf(document.activeElement);
    if(e.key==='ArrowDown'){e.preventDefault();items[(i+1)%items.length].focus()}
    else if(e.key==='ArrowUp'){e.preventDefault();items[(i-1+items.length)%items.length].focus()}
    else if(e.key==='Home'){e.preventDefault();items[0].focus()}
    else if(e.key==='End'){e.preventDefault();items[items.length-1].focus()}
    else if(e.key==='Tab')closeMenu();
  });
  let toastT;
  pmenu.addEventListener('click',e=>{
    const b=e.target.closest('button');if(!b)return;
    closeMenu();
    let t=document.getElementById('toast');
    if(!t){t=document.createElement('div');t.id='toast';t.className='toast';t.setAttribute('role','status');document.body.appendChild(t)}
    t.textContent='Demo only: "'+b.dataset.r+'" works on the device, not on this page.';
    t.style.display='block';clearTimeout(toastT);toastT=setTimeout(()=>t.style.display='none',2600);
  });
  let current='main';
  function show(first){
    const id=(location.hash||'#').slice(1)||'main';
    current=document.getElementById('s-'+id)?id:'main';
    document.querySelectorAll('.screen').forEach(s=>s.classList.toggle('on',s.id==='s-'+current));
    closeMenu();
    atitle.textContent=titles[current];
    back.style.visibility=current==='main'?'hidden':'visible';
    power.style.display=current==='main'?'':'none';
    if(!first){
      app.scrollIntoView({behavior:'smooth',block:'start'});
      // keyboard / screen reader: the focused row just disappeared, so move focus to the new screen title
      atitle.tabIndex=-1;atitle.focus({preventScroll:true});
    }
  }
  app.addEventListener('click',e=>{
    const g=e.target.closest('[data-go]');
    if(g) location.hash=g.dataset.go;
  });
  // keyboard: rows that act like buttons are <div>s, so make them focusable and let Enter / Space press them
  const isRow=r=>!r.querySelector('input,button,a,select,textarea');
  app.querySelectorAll('.set.tap,.set[data-go]').forEach(r=>{if(isRow(r)){r.tabIndex=0;r.setAttribute('role','button')}});
  app.addEventListener('keydown',e=>{
    if(e.key!=='Enter'&&e.key!==' ')return;
    const r=e.target;
    if(!(r instanceof HTMLElement)||!r.matches('.set.tap,.set[data-go]')||r.getAttribute('role')!=='button')return;
    e.preventDefault();r.click();
  });
  back.addEventListener('click',()=>{const p=parents[current]||'main';location.hash=p==='main'?'':p});
  window.addEventListener('hashchange',()=>show(false));
  show(true);

  document.getElementById('lang').addEventListener('click',e=>{
    const b=e.target.closest('button');if(!b)return;
    document.querySelectorAll('#lang button').forEach(x=>x.classList.toggle('on',x===b));
  });
  document.getElementById('camq').addEventListener('input',e=>{
    const q=e.target.value.toLowerCase();
    document.querySelectorAll('#camlist .set').forEach(r=>r.style.display=r.textContent.toLowerCase().includes(q)?'':'none');
  });
  const sysModes=['All system apps (tap to switch)','Enabled system apps (tap to switch)','Disabled system apps (tap to switch)'];let sm=0;
  document.getElementById('sysfilter').addEventListener('click',()=>{sm=(sm+1)%3;document.getElementById('sysfv').textContent=sysModes[sm]});
// CSP has no inline handlers: buttons with data-href open that page
document.addEventListener('click',e=>{const b=e.target.closest('[data-href]');if(b)location.href=b.dataset.href});
