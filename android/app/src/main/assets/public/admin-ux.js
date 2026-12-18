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
})();
