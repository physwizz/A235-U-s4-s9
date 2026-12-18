// Bounded chat search index. Normalized fields are computed once on insert, not on every query.
const MAX_INDEX = 800;
const MAX_RESULTS = 40;
const index = new Map();
const normalize = value => String(value || '').toLocaleLowerCase();
const prepare = message => ({
  ...message,
  _searchText: normalize(message.text),
  _searchNick: normalize(message.nick)
});
const put = message => {
  if (!message || message.id == null) return;
  const key = String(message.id);
  index.delete(key);
  index.set(key, prepare(message));
  while (index.size > MAX_INDEX) index.delete(index.keys().next().value);
};
self.onmessage = event => {
  const data = event.data || {};
  if (data.type === 'seed') {
    if (!data.append) index.clear();
    for (const message of (data.messages || [])) put(message);
    return;
  }
  if (data.type === 'upsert') { put(data.message); return; }
  if (data.type === 'remove') { index.delete(String(data.id)); return; }
  if (data.type === 'clear') { index.clear(); return; }
  if (data.type === 'search') {
    const query = String(data.query || '').trim();
    const needle = normalize(query);
    if (needle.length < 2) { self.postMessage({ type: 'results', requestId: data.requestId, query, ids: [] }); return; }
    const ids = [];
    // Iterate newest-first so the bounded result set is relevant to recent conversations.
    const rows = Array.from(index.entries());
    for (let i = rows.length - 1; i >= 0 && ids.length < MAX_RESULTS; i--) {
      const [id, message] = rows[i];
      if (message._searchText.includes(needle) || message._searchNick.includes(needle)) ids.push(id);
    }
    self.postMessage({ type: 'results', requestId: data.requestId, query, ids });
  }
};
