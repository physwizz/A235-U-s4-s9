import { listZip, selectFiles, gitSha, asText, parseRepo, planMirror, chunkTree } from './admin-gitpush-core.js';

// GitPush: upload a zip and make a GitHub branch an exact copy of it, in one commit.
// Everything runs in the browser and talks to api.github.com directly; the token is never stored or sent to zestest.
(() => {
  'use strict';
  const section = document.getElementById('sec-gitpush');
  if (!section) return;
  const GH = 'https://api.github.com';
  const PAR = 8;
  const $ = (tag, value, cls) => { const e = document.createElement(tag); if (value != null) e.textContent = value; if (cls) e.className = cls; return e; };
  const field = (label, input) => { const l = $('label'); l.append($('span', label), input); return l; };
  const input = (ph, type = 'text') => { const i = $('input', null, 'field'); i.type = type; i.placeholder = ph; i.dir = 'ltr'; i.spellcheck = false; i.autocapitalize = 'off'; i.autocomplete = 'off'; return i; };

  const repo = input('dayrdead-dev/Project-Zest أو رابط الريبو');
  const token = input('github_pat_… / ghp_…', 'password');
  const branch = input('الفرع الافتراضي');
  const folder = input('/ (جذر الريبو)');
  const message = input('Upload archive');
  const strip = $('input'); strip.type = 'checkbox'; strip.checked = true;
  const stripL = $('label', null, 'rowc'); stripL.append(strip, $('span', ' شيل الفولدر الرئيسي لو الأرشيف كله جواه'));
  const file = $('input'); file.type = 'file'; file.accept = '.zip,application/zip'; file.hidden = true;
  const drop = $('label', null, 'z-gp-drop'); const dropName = $('b', 'اختار ملف zip'); const dropSize = $('small', 'أو اسحبه هنا', 'muted');
  drop.append(file, $('span', '📦', 'z-gp-ico'), dropName, dropSize);
  const more = $('details', null, 'z-gp-more'); more.append($('summary', 'إعدادات إضافية'), field('الفرع', branch), field('فولدر جوه الريبو', folder), field('رسالة الكوميت', message), stripL);
  const warn = $('p', '⚠️ أي ملف في الفرع مش موجود في الـ zip هيتمسح. الفرع هيبقى نسخة من الأرشيف بالظبط (والتاريخ القديم بيفضل في الكوميتات).', 'z-gp-warn');
  const go = $('button', 'امسح الفرع وارفع الـ zip', 'btn p'); go.type = 'button';
  const status = $('p', null, 'muted z-gp-status'); status.setAttribute('role', 'status');
  const track = $('div', null, 'z-gp-track'); const bar = $('div', null, 'z-gp-bar'); track.append(bar); track.hidden = true;
  const link = $('a', 'افتح الريبو ←', 'btn sm'); link.target = '_blank'; link.rel = 'noopener'; link.hidden = true;

  const card = $('section', null, 'card z-gp');
  card.append(
    $('h2', 'GitPush — رفع zip على GitHub'),
    $('p', 'بيفك الأرشيف في المتصفح ويخلي الفرع نسخة منه في كوميت واحد. التوكن مش بيتحفظ ولا بيتبعت لأي سيرفر غير GitHub.', 'muted'),
    field('الريبو', repo), field('توكن GitHub (Contents: Read and write)', token), drop, more, warn, go, track, status, link,
  );
  section.append(card);

  try { repo.value = localStorage.getItem('zgp_repo') || ''; branch.value = localStorage.getItem('zgp_branch') || ''; } catch { /* storage blocked */ }

  let zip = null, running = false;
  const fmt = (n) => n < 1048576 ? (n / 1024).toFixed(1) + ' KB' : (n / 1048576).toFixed(2) + ' MB';
  const pick = (f) => { if (!f) return; zip = f; dropName.textContent = f.name; dropSize.textContent = fmt(f.size); };
  file.addEventListener('change', () => pick(file.files[0]));
  for (const t of ['dragenter', 'dragover']) drop.addEventListener(t, (e) => { e.preventDefault(); drop.classList.add('on'); });
  for (const t of ['dragleave', 'drop']) drop.addEventListener(t, (e) => { e.preventDefault(); drop.classList.remove('on'); });
  drop.addEventListener('drop', (e) => pick(e.dataTransfer.files[0]));
  addEventListener('beforeunload', (e) => { if (running) { e.preventDefault(); e.returnValue = ''; } });
  document.getElementById('out')?.addEventListener('click', () => { token.value = ''; });

  const say = (text, kind = '', progress) => {
    status.textContent = text; status.className = 'z-gp-status ' + (kind || 'muted');
    track.hidden = typeof progress !== 'number'; if (!track.hidden) bar.style.width = Math.round(progress * 100) + '%';
  };
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

  function api(tok) {
    return async function gh(method, path, body, tries = 0) {
      const res = await fetch(GH + path, {
        method, cache: 'no-store',
        headers: { Authorization: 'Bearer ' + tok, Accept: 'application/vnd.github+json', 'X-GitHub-Api-Version': '2022-11-28', ...(body ? { 'Content-Type': 'application/json' } : {}) },
        body: body ? JSON.stringify(body) : undefined,
      });
      if (res.ok) return res.status === 204 ? null : res.json();
      const left = res.headers.get('x-ratelimit-remaining');
      if ((res.status === 429 || res.status >= 500 || (res.status === 403 && (res.headers.get('retry-after') || left === '0'))) && tries < 5) {
        let wait = Number(res.headers.get('retry-after')) * 1000 || 2000 * 2 ** tries;
        const reset = Number(res.headers.get('x-ratelimit-reset'));
        if (left === '0' && reset) wait = Math.max(wait, reset * 1000 - Date.now() + 1000);
        say(`GitHub طلب نستنى شوية… (${Math.ceil(Math.min(wait, 120000) / 1000)} ثانية)`);
        await sleep(Math.min(wait, 120000));
        return gh(method, path, body, tries + 1);
      }
      let msg = res.statusText;
      try { msg = (await res.json()).message || msg; } catch { /* not json */ }
      throw Object.assign(new Error(`${res.status}: ${msg}`), { status: res.status });
    };
  }
  const b64 = (u8) => { let s = ''; for (let i = 0; i < u8.length; i += 0x8000) s += String.fromCharCode.apply(null, u8.subarray(i, i + 0x8000)); return btoa(s); };
  const enc = (p) => p.split('/').map(encodeURIComponent).join('/');
  async function pool(items, fn) {
    let i = 0;
    await Promise.all(Array.from({ length: Math.min(PAR, items.length) }, async () => { while (i < items.length) { const k = i++; await fn(items[k], k); } }));
  }

  go.addEventListener('click', async () => {
    if (running) return;
    link.hidden = true;
    const { owner, name } = parseRepo(repo.value);
    const tok = token.value.trim();
    if (!owner || !name) return say('اكتب الريبو بالشكل user/repo أو حط الرابط.', 'z-gp-err');
    if (!tok) return say('حط توكن GitHub.', 'z-gp-err');
    if (!zip) return say('اختار ملف zip الأول.', 'z-gp-err');
    if (typeof DecompressionStream === 'undefined') return say('المتصفح ده قديم ومش بيدعم فك الضغط. حدّثه.', 'z-gp-err');
    try { localStorage.setItem('zgp_repo', repo.value.trim()); localStorage.setItem('zgp_branch', branch.value.trim()); } catch { /* storage blocked */ }

    running = true; go.disabled = true;
    const gh = api(tok);
    const R = `/repos/${enc(owner)}/${enc(name)}`;
    try {
      say(`بيتأكد من ${owner}/${name}…`);
      const info = await gh('GET', R);
      if (info.permissions && !info.permissions.push) throw new Error('التوكن ده معندوش صلاحية كتابة على الريبو.');
      const br = branch.value.trim() || info.default_branch || 'main';

      say('بيقرا الأرشيف…');
      const files = selectFiles(listZip(new Uint8Array(await zip.arrayBuffer())), { strip: strip.checked, folder: folder.value });
      if (!confirm(`هيتمسح كل محتوى الفرع "${br}" في ${owner}/${name} ويتحط مكانه ${files.length} ملف من ${zip.name}. أكمل؟`)) { say('اتلغى.'); return; }

      let head = null, seeded = false;
      try { head = (await gh('GET', `${R}/git/ref/heads/${enc(br)}`)).object.sha; } catch (e) { if (e.status !== 404 && e.status !== 409) throw e; }
      if (!head) {
        let base = null;
        try { base = (await gh('GET', `${R}/git/ref/heads/${enc(info.default_branch)}`)).object.sha; } catch { /* empty repo */ }
        if (base) { await gh('POST', `${R}/git/refs`, { ref: 'refs/heads/' + br, sha: base }); head = base; }
        else { say('الريبو فاضي — بيعمل أول كوميت…'); head = (await gh('PUT', `${R}/contents/.gitkeep`, { message: 'Initial commit', content: '', branch: br })).commit.sha; seeded = true; }
      }

      say('بيقارن بالموجود في الريبو…', '', 0);
      const headCommit = await gh('GET', `${R}/git/commits/${head}`);
      const existing = new Map(), known = new Set();
      try {
        const t = await gh('GET', `${R}/git/trees/${headCommit.tree.sha}?recursive=1`);
        for (const n of t.tree) if (n.type === 'blob') { existing.set(n.path, n); known.add(n.sha); }
      } catch { /* dedupe is only an optimisation */ }
      if (seeded) existing.clear();

      let done = 0;
      await pool(files, async (f) => {
        f.bytes = await f.read(); f.sha = await gitSha(f.bytes); f.text = asText(f.bytes);
        if (++done % 25 === 0 || done === files.length) say(`بيجهز الملفات… ${done}/${files.length}`, '', done / files.length);
      });
      const plan = planMirror(files, existing, known);

      let up = 0;
      await pool(plan.upload, async (f) => {
        const blob = await gh('POST', `${R}/git/blobs`, { content: b64(f.bytes), encoding: 'base64' });
        plan.tree.push({ path: f.path, mode: f.mode, type: 'blob', sha: blob.sha });
        say(`بيرفع الصور والملفات الثنائية… ${++up}/${plan.upload.length} — متقفلش الصفحة`, '', up / plan.upload.length);
      });
      for (const f of files) f.bytes = f.text = null;

      say('بيعمل الكوميت…', '', 1);
      let tree = null;
      for (const part of chunkTree(plan.tree)) tree = (await gh('POST', `${R}/git/trees`, tree ? { base_tree: tree, tree: part } : { tree: part })).sha;
      if (tree === headCommit.tree.sha) { say(`مفيش تغيير: الفرع مطابق للأرشيف بالفعل (${files.length} ملف).`, 'z-gp-ok'); return; }

      const commit = await gh('POST', `${R}/git/commits`, { message: message.value.trim() || `Upload ${zip.name}`, tree, parents: [head] });
      await gh('PATCH', `${R}/git/refs/heads/${enc(br)}`, { sha: commit.sha, force: false });
      const changed = files.length - plan.unchanged;
      say(`تم ✓ ${changed} ملف اتحدّث` + (plan.unchanged ? ` · ${plan.unchanged} زي ما هو` : '') + (plan.removed ? ` · ${plan.removed} اتمسح` : '') + ` — ${owner}/${name} (${br})`, 'z-gp-ok');
      link.href = `${info.html_url}/commit/${commit.sha}`; link.hidden = false;
    } catch (e) {
      const m = e.status === 401 ? 'التوكن غلط أو منتهي.'
        : e.status === 404 ? 'الريبو مش موجود، أو التوكن معندوش صلاحية عليه (Contents: Read and write).'
        : e.status === 409 ? 'الفرع اتغير أثناء الرفع. جرّب تاني.'
        : e instanceof TypeError ? 'المتصفح منع الاتصال بـ api.github.com. اتأكد إن _headers الجديد اتنشر (Content-Security-Policy لصفحة الأدمن فيها https://api.github.com)، واعمل ريفريش قوي، وجرّب من غير VPN أو مانع إعلانات.'
        : e.message;
      say('حصل خطأ: ' + m, 'z-gp-err');
    } finally { running = false; go.disabled = false; }
  });
})();
