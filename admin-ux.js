/* Admin UX layer: navigation search and stronger tab accessibility.
   Intentionally isolated from the legacy admin styles and business logic. */
(() => {
  'use strict';
  const tabs = document.getElementById('tabs');
  const panel = document.getElementById('panel');
  if (!tabs || !panel) return;

  const ar = () => (document.documentElement.lang || 'ar').toLowerCase().startsWith('ar');
  const searchWrap = document.createElement('div');
  searchWrap.className = 'adm-nav-search';
  const search = document.createElement('input');
  search.type = 'search';
  search.id = 'adm-nav-search';
  search.className = 'field';
  search.autocomplete = 'off';
  search.spellcheck = false;
  search.setAttribute('aria-keyshortcuts', 'Control+K Meta+K');
  searchWrap.append(search);
  tabs.parentNode.insertBefore(searchWrap, tabs);

  const tabButtons = () => [...tabs.querySelectorAll('[role="tab"]')];
  const available = button => !button.hidden && getComputedStyle(button).display !== 'none';
  const updateLanguage = () => {
    search.placeholder = ar() ? 'بحث سريع في الأقسام…' : 'Quick section search…';
    search.setAttribute('aria-label', ar() ? 'بحث سريع في أقسام لوحة الإدارة' : 'Quick search admin sections');
  };
  updateLanguage();
  new MutationObserver(updateLanguage).observe(document.documentElement, { attributes: true, attributeFilter: ['lang'] });

  // sidebar groups: collapsible headings (not tabs, so arrow-key navigation is unchanged); all open while searching
  const groups = [...tabs.querySelectorAll('.adm-grp')];
  const setGroup = (g, open) => { g.classList.toggle('shut', !open); g.querySelector('.adm-grp-h').setAttribute('aria-expanded', String(open)); };
  groups.forEach(g => g.querySelector('.adm-grp-h').addEventListener('click', () => setGroup(g, g.classList.contains('shut'))));
  const groupLabels = () => groups.forEach(g => { g.querySelector('b').textContent = ar() ? g.getAttribute('aria-label') : g.dataset.grpEn; });
  const syncGroups = () => groups.forEach(g => {
    const q = search.value.trim();
    g.hidden = !!q && ![...g.querySelectorAll('[role="tab"]')].some(b => !b.hidden);
    if (q) setGroup(g, true);
  });
  const filter = () => {
    const query = search.value.trim().toLocaleLowerCase();
    tabButtons().forEach(button => {
      const match = !query || button.textContent.toLocaleLowerCase().includes(query);
      button.dataset.searchMatch = match ? '1' : '0';
      button.hidden = !match;
    });
    syncGroups();
  };
  groupLabels();
  new MutationObserver(groupLabels).observe(document.documentElement, { attributes: true, attributeFilter: ['lang'] });
  search.addEventListener('input', filter);
  search.addEventListener('keydown', event => {
    if (event.key === 'Escape') {
      search.value = '';
      filter();
      search.blur();
    } else if (event.key === 'Enter') {
      const first = tabButtons().find(button => available(button));
      if (first) {
        event.preventDefault();
        search.value = '';
        filter();
        first.click();
        first.focus();
      }
    }
  });

  document.addEventListener('keydown', event => {
    if (!(event.ctrlKey || event.metaKey) || event.key.toLowerCase() !== 'k') return;
    const target = event.target;
    if (target && (target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(target.tagName))) return;
    if (panel.hidden) return;
    event.preventDefault();
    search.focus();
    search.select();
  });

  tabButtons().forEach(button => {
    const name = button.dataset.tab;
    button.setAttribute('aria-controls', `sec-${name}`);
    button.setAttribute('aria-selected', 'false');
    button.tabIndex = -1;
    const section = document.getElementById(`sec-${name}`);
    if (section) {
      section.setAttribute('aria-labelledby', button.id || (button.id = `tab-${name}`));
      section.tabIndex = -1;
    }
  });

  document.addEventListener('zadm:tab', event => {
    const active = event.detail;
    tabButtons().forEach(button => {
      const selected = button.dataset.tab === active;
      button.setAttribute('aria-selected', String(selected));
      button.tabIndex = selected ? 0 : -1;
    });
    // the active tab's group is always open
    const cur = tabs.querySelector(`[data-tab="${active}"]`)?.closest('.adm-grp');
    if (cur) setGroup(cur, true);
    const section = document.getElementById(`sec-${active}`);
    if (section) section.setAttribute('aria-label', section.querySelector('h2')?.textContent || (ar() ? 'محتوى القسم' : 'Section content'));
  });

  // ---- shared UI helpers (empty state, skeleton, "load more", sample data) ----
  const ui = {
    empty(title, hint, label, onAction) {
      const box = document.createElement('div');
      box.className = 'adm-empty';
      const b = document.createElement('b'); b.textContent = title; box.append(b);
      if (hint) { const p = document.createElement('span'); p.textContent = hint; box.append(p); }
      if (label && onAction) {
        const btn = document.createElement('button');
        btn.type = 'button'; btn.className = 'btn p sm'; btn.textContent = label; btn.onclick = onAction;
        box.append(btn);
      }
      return box;
    },
    skeleton(rows = 3) {
      const box = document.createElement('div');
      box.className = 'adm-skel'; box.setAttribute('aria-hidden', 'true');
      for (let i = 0; i < rows; i++) box.append(document.createElement('i'));
      return box;
    },
    // keep the first `per` children visible, reveal `per` more per click; a search box (`filterInput`) shows everything
    paginate(list, per = 20, filterInput) {
      const items = () => [...list.children].filter(n => !n.classList.contains('adm-more'));
      list.nextElementSibling?.classList.contains('adm-more') && list.nextElementSibling.remove();
      list.classList.remove('adm-pg-off');
      const all = items();
      all.forEach((n, i) => n.classList.toggle('adm-pg-hide', i >= per));
      if (all.length <= per) return;
      let shown = per;
      const wrap = document.createElement('div'); wrap.className = 'adm-more';
      const btn = document.createElement('button'); btn.type = 'button'; btn.className = 'btn sm';
      const label = () => `${ar() ? 'حمّل المزيد' : 'Load more'} (${Math.min(shown, all.length)}/${all.length})`;
      btn.textContent = label();
      btn.onclick = () => {
        shown += per;
        all.forEach((n, i) => n.classList.toggle('adm-pg-hide', i >= shown));
        if (shown >= all.length) wrap.remove(); else btn.textContent = label();
      };
      wrap.append(btn);
      list.after(wrap);
      if (filterInput && !filterInput._pg) {
        filterInput._pg = true;
        filterInput.addEventListener('input', () => list.classList.toggle('adm-pg-off', !!filterInput.value.trim()));
      }
    },
  };
  window.admUI = ui;

  // sample data for trying the layout on long / short / empty lists: add ?demo=1 to the admin URL, then sign in.
  // Purely client-side; it never calls the API and never stores anything.
  if (new URLSearchParams(location.search).get('demo') === '1') {
    const home = document.getElementById('sec-home');
    if (home) {
      const card = document.createElement('div');
      card.className = 'card adm-demo';
      const h = document.createElement('h2');
      h.textContent = ar() ? 'بيانات تجريبية' : 'Sample data';
      const tag = document.createElement('span'); tag.className = 'adm-demo-tag'; tag.textContent = ar() ? 'مش حقيقية' : 'not real';
      h.append(tag);
      const list = document.createElement('div'); list.className = 'ac-list';
      const names = ar() ? ['اقتراح: وضع ليلي', 'بلاغ: خطأ في التحميل', 'طلب: ROM جديد'] : ['Suggestion: night mode', 'Report: download bug', 'Request: new ROM'];
      for (let i = 1; i <= 45; i++) {
        const row = document.createElement('div'); row.className = 'ac-list-item';
        const col = document.createElement('div');
        const b = document.createElement('b'); b.textContent = `${names[i % 3]} #${i}`;
        const sm = document.createElement('small'); sm.textContent = new Date(Date.now() - i * 3600e3).toLocaleString();
        col.append(b, sm); row.append(col); list.append(row);
      }
      card.append(h, list, ui.empty(ar() ? 'مفيش حاجة هنا' : 'Nothing here', ar() ? 'كده شكل القايمة الفاضية.' : 'This is how an empty list looks.'));
      home.prepend(card);
      ui.paginate(list, 10);
    }
  }
})();
