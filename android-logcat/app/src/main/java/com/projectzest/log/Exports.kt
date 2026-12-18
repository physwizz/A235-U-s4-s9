package com.projectzest.log

/**
 * تصدير النتايج لصيغ أدوات الـ CI: SARIF 2.1.0 (GitHub Code Scanning) وJUnit XML.
 * كود Kotlin صافي (من غير أندرويد) عشان الـ CLI يستخدمه.
 */
object Exports {
    private fun js(s: String) = buildString {
        append('"')
        for (c in s) when {
            c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c == '\n' -> append("\\n")
            c == '\r' -> append("\\r"); c == '\t' -> append("\\t"); c < ' ' -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
        append('"')
    }

    private fun xml(s: String) = buildString {
        for (c in s) when {
            c == '&' -> append("&amp;"); c == '<' -> append("&lt;"); c == '>' -> append("&gt;")
            c == '"' -> append("&quot;"); c == '\'' -> append("&apos;")
            // محارف التحكم ممنوعة في XML 1.0 (غير tab وCR وLF)
            c < ' ' && c != '\t' && c != '\n' && c != '\r' -> {}
            else -> append(c)
        }
    }

    private val frameRe = Regex("""\(([\w$.\-]+\.(?:kt|java)):(\d+)\)""")

    /** من frame زي `com.me.A.f(A.kt:12)` بنطلّع اسم الملف والسطر. بنرجع لملف اللوج لو مفيش frame. */
    internal fun location(f: Finding, fallbackUri: String): Pair<String, Int> {
        val m = f.frame?.let { frameRe.find(it) } ?: return fallbackUri to 1
        return m.groupValues[1] to (m.groupValues[2].toIntOrNull() ?: 1).coerceAtLeast(1)
    }

    internal fun level(f: Finding) = when (f.severity) { SEV_CRASH, SEV_HANG -> "error"; SEV_SYSTEM -> "warning"; else -> "note" }

    /** ملاحظة: الـ uri هو اسم الملف بس (من غير مسار)، فـ GitHub ممكن ما يربطه بملف في الريبو لو في أكتر من ملف بنفس الاسم. */
    fun sarif(findings: List<Finding>, logName: String = "log.txt"): String {
        val kinds = findings.map { it.kind }.distinct()
        val rules = kinds.joinToString(",") { """{"id":${js(it)},"name":${js(it)},"shortDescription":{"text":${js(it)}}}""" }
        val results = findings.joinToString(",") { f ->
            val (uri, line) = location(f, logName)
            val text = buildString {
                append(f.title)
                if (f.count > 1) append(" (×${f.count})")
                if (f.why.isNotBlank()) append("\n").append(f.why)
                if (f.fix.isNotBlank()) append(tr("\nالحل: ", "\nFix: ")).append(f.fix)
            }
            """{"ruleId":${js(f.kind)},"level":"${level(f)}","message":{"text":${js(text)}},""" +
                """"locations":[{"physicalLocation":{"artifactLocation":{"uri":${js(uri)}},"region":{"startLine":$line}}}]}"""
        }
        return """{"${'$'}schema":"https://json.schemastore.org/sarif-2.1.0.json","version":"2.1.0",""" +
            """"runs":[{"tool":{"driver":{"name":"Zest Log","rules":[$rules]}},"results":[$results]}]}"""
    }

    /** كل مشكلة = testcase فاشل. لو مفيش مشاكل بنطلّع testcase واحد ناجح عشان بعض الأدوات بترفض suite فاضي. */
    fun junit(findings: List<Finding>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        val tests = maxOf(findings.size, 1)
        sb.append("<testsuite name=\"zest-log\" tests=\"$tests\" failures=\"${findings.size}\" errors=\"0\">\n")
        if (findings.isEmpty()) sb.append("  <testcase classname=\"zest-log\" name=\"no problems found\"/>\n")
        for (f in findings) {
            val name = xml(f.title.take(200) + if (f.count > 1) " (x${f.count})" else "")
            sb.append("  <testcase classname=\"${xml(f.kind)}\" name=\"$name\">\n")
            sb.append("    <failure message=\"${xml(f.message.lineSequence().firstOrNull().orEmpty().take(200))}\" type=\"${xml(f.kind)}\">")
            sb.append(xml(f.markdown())).append("</failure>\n  </testcase>\n")
        }
        sb.append("</testsuite>\n")
        return sb.toString()
    }
}
