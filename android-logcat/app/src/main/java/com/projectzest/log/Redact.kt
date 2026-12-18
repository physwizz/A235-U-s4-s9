package com.projectzest.log

/** بيشيل البيانات الحساسة من النص قبل ما يتبعت لأي خدمة خارجية (best-effort، راجع المعاينة دايماً). */
object Redact {
    /** مفاتيح بصيغ معروفة. بتتشال الأول قبل القواعد العامة عشان الاستبدال يبقى واضح (<aws-key> مش <secret>). */
    private val known = listOf(
        Regex("""https://hooks\.slack\.com/services/[\w/\-]+""") to "<webhook>",
        Regex("""https://(?:ptb\.|canary\.)?discord(?:app)?\.com/api/webhooks/[\w/\-]+""") to "<webhook>",
        Regex("""\b(?:AKIA|ASIA)[0-9A-Z]{16}\b""") to "<aws-key>",
        Regex("""\bgithub_pat_\w{20,}""") to "<github-token>",
        Regex("""\bgh[pousr]_[A-Za-z0-9]{30,}""") to "<github-token>",
        Regex("""\bsk-[A-Za-z0-9_\-]{20,}""") to "<api-key>",
        Regex("""\bAIza[0-9A-Za-z_\-]{30,}""") to "<api-key>",
        Regex("""\bxox[abprs]-[A-Za-z0-9\-]{10,}""") to "<slack-token>",
        Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----[\s\S]*?(?:-----END [A-Z ]*PRIVATE KEY-----|$)""") to "<private-key>",
    )

    private val rules = listOf(
        Regex("""(?i)(authorization\s*[:=]\s*)(?:bearer|basic)?\s*[\w.\-+/=]{8,}""") to "$1<redacted>",
        Regex("""(?i)\bbearer\s+[\w.\-+/=]{12,}""") to "Bearer <token>",
        Regex("""eyJ[\w-]{8,}\.[\w-]{8,}\.[\w-]{4,}""") to "<jwt>",
        Regex("""(?i)((?:api[_-]?key|access[_-]?token|refresh[_-]?token|token|secret|password|passwd|pwd|session[_-]?id|sid)["']?\s*[:=]\s*["']?)[^\s"'&,;]+""") to "$1<redacted>",
        Regex("""(?i)([?&](?:key|token|auth|password|secret|sig|signature)=)[^&\s]+""") to "$1<redacted>",
        Regex("""[\w.+\-]+@[\w\-]+(?:\.[\w\-]+)+""") to "<email>",
        // اسم المستخدم جوه مسارات الكمبيوتر (لوج جه من CI أو من جهاز المطوّر)
        Regex("""(?i)(/home/|/Users/|[A-Z]:\\Users\\)[^/\\\s]+""") to "$1<user>",
        Regex("""\+\d{1,3}[\d\- ]{7,13}\d""") to "<phone>",
        Regex("""\b01[0125]\d{8}\b""") to "<phone>",
        Regex("""\b\d{3}[- ]\d{3}[- ]\d{4}\b""") to "<phone>",
        Regex("""\b[A-Za-z0-9+/_\-]{40,}={0,2}""") to "<secret>",
    )

    /** رقم بطاقة: 15-16 رقم (أو 4 مجموعات) واتأكدنا بـ Luhn عشان الأرقام العادية (timestamps مثلاً) ما تتشالش. */
    private val cardRe = Regex("""\b(?:\d{4}[ \-]\d{4}[ \-]\d{4}[ \-]\d{1,7}|\d{15,16})\b""")

    /** IPv4: لازم كل جزء ≤ 255، وما يكونش جزء من رقم إصدار (v1.2.3.4) أو أطول (1.2.3.4.5). 127.0.0.1 و0.0.0.0 مش حساسين. */
    private val ipRe = Regex("""(?<![\w.\-])(?:\d{1,3}\.){3}\d{1,3}(?![\w\-]|\.\d)""")
    private val ipKeep = setOf("127.0.0.1", "0.0.0.0")

    internal fun luhn(s: String): Boolean {
        val d = s.filter { it.isDigit() }
        if (d.length !in 13..19) return false
        var sum = 0
        var dbl = false
        for (i in d.length - 1 downTo 0) {
            var n = d[i] - '0'
            if (dbl) { n *= 2; if (n > 9) n -= 9 }
            sum += n
            dbl = !dbl
        }
        return sum % 10 == 0
    }

    private fun validIp(s: String) = s in ipKeep || s.split('.').all { it.toInt() in 0..255 }

    fun apply(text: String): String {
        var t = text
        for ((re, rep) in known) t = re.replace(t, rep)
        t = cardRe.replace(t) { m -> if (luhn(m.value)) "<card>" else m.value }
        for ((re, rep) in rules) t = re.replace(t, rep)
        // الـ IP بعد باقي القواعد؛ ومن غير القاعدة القديمة اللي كانت بتشيل أي 4 أرقام بينهم نقط
        t = ipRe.replace(t) { m -> if (m.value in ipKeep) m.value else if (validIp(m.value)) "<ip>" else m.value }
        return t
    }
}
