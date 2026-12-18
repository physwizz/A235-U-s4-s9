package com.projectzest.log

/** تقرير HTML كامل (RTL، بدون أي موارد خارجية) للمشاركة أو الطباعة كـ PDF. */
object Report {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun html(findings: List<Finding>, meta: String, title: String = tr("تقرير Zest Log", "Zest Log report"), date: String = ""): String {
        val sorted = findings.sortedWith(compareBy({ it.severity }, { it.index }))
        val sb = StringBuilder()
        sb.append("""<!doctype html><html lang="${if (Lang.ar) "ar" else "en"}" dir="${if (Lang.ar) "rtl" else "ltr"}"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>${esc(title)}</title>
<style>
:root{--bg:#f8fafc;--fg:#0f172a;--mut:#475569;--card:#fff;--line:#cbd5e1;--bad:#b3261e;--ok:#386a20;--code:#eef2f7}
@media(prefers-color-scheme:dark){:root{--bg:#020617;--fg:#e2e8f0;--mut:#94a3b8;--card:#0b1220;--line:#334155;--bad:#f2b8b5;--ok:#a3d78a;--code:#111a2e}}
body{font-family:system-ui,sans-serif;background:var(--bg);color:var(--fg);margin:0;padding:16px;line-height:1.7;max-width:900px;margin-inline:auto}
h1{font-size:1.5rem;margin:.2em 0}.meta{color:var(--mut);margin-bottom:1rem}
table{border-collapse:collapse;width:100%;margin:1rem 0}th,td{border:1px solid var(--line);padding:6px 8px;text-align:start;font-size:.9rem}
.card{background:var(--card);border:1px solid var(--line);border-radius:24px;padding:12px 18px;margin:14px 0;break-inside:avoid}
.k{color:var(--bad);font-weight:700}.sev1 .k,.sev2 .k,.sev3 .k{color:var(--mut)}
code,pre{direction:ltr;text-align:left;background:var(--code);border-radius:6px;font-family:ui-monospace,monospace;font-size:.8rem}
pre{padding:8px;overflow:auto;white-space:pre-wrap;word-break:break-all}code{padding:1px 4px}
details{margin:.4rem 0}summary{cursor:pointer;color:var(--mut)}
.dist{margin:1rem 0}.bar{position:relative;margin:4px 0;background:var(--code);border-radius:8px;overflow:hidden;min-height:1.6rem}
.bar i{display:block;position:absolute;inset-block:0;inset-inline-start:0;background:var(--line);opacity:.8}.bar span{position:relative;padding:2px 8px;font-size:.85rem}
@media print{details{display:block}details>summary{display:none}}
</style></head><body>
""")
        sb.append("<h1>${esc(title)}</h1><div class=\"meta\">${esc(meta)}${if (date.isNotBlank()) " · " + esc(date) else ""}</div>\n")
        if (sorted.isNotEmpty()) {
            // توزيع المشاكل حسب المجموعة (بعدد مرات الحدوث)، أعمدة CSS بس من غير JavaScript
            val byGroup = sorted.groupBy { it.group }.mapValues { e -> e.value.sumOf { it.count } }
            val total = byGroup.values.sum().coerceAtLeast(1)
            sb.append("<div class=\"dist\">")
            for ((g, n) in byGroup) sb.append("<div class=\"bar\"><i style=\"width:${n * 100 / total}%\"></i><span>${esc(g)}: $n</span></div>")
            sb.append("</div>\n")
        }
        sb.append(tr("<table><tr><th>#</th><th>المجموعة</th><th>النوع</th><th>العنوان</th><th>مرات</th></tr>\n", "<table><tr><th>#</th><th>Group</th><th>Type</th><th>Title</th><th>Count</th></tr>\n"))
        sorted.forEachIndexed { n, f ->
            sb.append("<tr><td>${n + 1}</td><td>${esc(f.group)}</td><td>${esc(f.kind)}</td><td dir=\"ltr\">${esc(f.title.take(100))}</td><td>${f.count}</td></tr>\n")
        }
        sb.append("</table>\n")
        sorted.forEachIndexed { n, f ->
            sb.append("<div class=\"card sev${f.severity}\"><div><span class=\"k\">${n + 1}. ${esc(f.kind)}</span>")
            if (f.count > 1) sb.append(" ×${f.count}")
            sb.append("</div>")
            sb.append("<div dir=\"ltr\"><strong>${esc(f.title)}</strong></div>")
            if (f.pkg.isNotBlank() || f.time.isNotBlank())
                sb.append("<div class=\"meta\">${esc(f.pkg)} ${esc(f.time)}</div>")
            if (f.message.isNotBlank()) sb.append("<pre>${esc(f.message.take(400))}</pre>")
            sb.append(tr("<p><b>السبب المحتمل:</b> ${esc(f.why).replace("\n", "<br>")}</p>", "<p><b>Likely cause:</b> ${esc(f.why).replace("\n", "<br>")}</p>"))
            sb.append(tr("<p><b>الحل المقترح:</b> ${esc(f.fix).replace("\n", "<br>")}</p>", "<p><b>Suggested fix:</b> ${esc(f.fix).replace("\n", "<br>")}</p>"))
            if (f.frame != null) sb.append(tr("<p><b>المكان:</b> <code>${esc(f.frame)}</code></p>", "<p><b>Location:</b> <code>${esc(f.frame)}</code></p>"))
            if (f.trace.isNotBlank()) sb.append(tr("<details open><summary>الـ trace</summary><pre>${esc(f.trace.lines().take(60).joinToString("\n"))}</pre></details>", "<details open><summary>Trace</summary><pre>${esc(f.trace.lines().take(60).joinToString("\n"))}</pre></details>"))
            if (f.context.isNotEmpty()) sb.append(tr("<details><summary>السياق قبل المشكلة (${f.context.size} سطر)</summary><pre>${esc(f.context.joinToString("\n"))}</pre></details>", "<details><summary>Context before the problem (${f.context.size} lines)</summary><pre>${esc(f.context.joinToString("\n"))}</pre></details>"))
            sb.append("</div>\n")
        }
        if (sorted.isEmpty()) sb.append(tr("<p>ما لقيتش كراش أو ANR في النص.</p>", "<p>No crash or ANR found in the text.</p>"))
        sb.append("</body></html>")
        return sb.toString()
    }
}
