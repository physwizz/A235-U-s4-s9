// Pure configuration and formatting helpers shared by the Worker core and bot modules.
export const cfg = async (env) => await env.ZEST.get('site:cfg', 'json') || { banner: '', maint: false, channel: '' };
// editor markup -> Telegram HTML: **bold**, [text](https://link), and quoted lines
export const toHtml = s => s.replace(/\r/g, '').replace(/[&<>\"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '\"': '&quot;' }[c]))
    .replace(/\*\*([^\n]+?)\*\*/g, '<b>$1</b>')
    .replace(/\[([^\]\n]+)\]\((https?:\/\/[^\s)]+)\)/g, '<a href="$2">$1</a>')
    .replace(/(?:^&gt; ?.*(?:\n|$))+/gm, q => '<blockquote>' + q.replace(/\n$/, '').replace(/^&gt; ?/gm, '') + '</blockquote>' + (q.endsWith('\n') ? '\n' : ''));
