package com.projectzest.log

/**
 * زي audit2allow: بيقرا رسائل `avc: denied` (من logcat أو dmesg) ويطلّع قواعد allow جاهزة،
 * بصيغة .te (للـ ROM: device/vendor sepolicy) وبصيغة sepolicy.rule (لـ Magisk/KernelSU module).
 * صافي من غير أندرويد، فبيشتغل في الـ CLI كمان.
 */
object Sepolicy {
    class Denial(val src: String, val tgt: String, val cls: String, val perms: List<String>, val comm: String, val permissive: Boolean)

    private val avcRe = Regex("""avc:\s+denied\s+\{\s*([^}]*?)\s*\}\s+for\s+(.*)""")
    private val fieldRe = Regex("""(\w+)=("[^"]*"|\S+)""")

    /** "u:r:untrusted_app:s0:c12,c257" → "untrusted_app". */
    private fun type(ctx: String): String? = ctx.split(':').getOrNull(2)?.takeIf { it.isNotBlank() }

    fun parse(text: String): List<Denial> {
        val out = ArrayList<Denial>()
        for (line in text.lineSequence()) {
            if (!line.contains("avc:")) continue
            val m = avcRe.find(line) ?: continue
            val f = fieldRe.findAll(m.groupValues[2]).associate { it.groupValues[1] to it.groupValues[2].trim('"') }
            val src = f["scontext"]?.let(::type) ?: continue
            val tgt = f["tcontext"]?.let(::type) ?: continue
            val cls = f["tclass"] ?: continue
            val perms = m.groupValues[1].split(Regex("\\s+")).filter { it.isNotBlank() }
            if (perms.isEmpty()) continue
            out += Denial(src, tgt, cls, perms, f["comm"].orEmpty(), f["permissive"] == "1")
        }
        return out
    }

    /** قاعدة واحدة لكل (source, target, class) والصلاحيات متجمعة. magisk = صيغة sepolicy.rule (من غير : و;). */
    fun rules(ds: List<Denial>, magisk: Boolean = false): List<String> {
        val g = LinkedHashMap<Triple<String, String, String>, java.util.TreeSet<String>>()
        for (d in ds) g.getOrPut(Triple(d.src, d.tgt, d.cls)) { java.util.TreeSet() }.addAll(d.perms)
        return g.map { (k, p) ->
            val perms = if (p.size == 1) p.first() else p.joinToString(" ", "{ ", " }")
            if (magisk) "allow ${k.first} ${k.second} ${k.third} $perms" else "allow ${k.first} ${k.second}:${k.third} $perms;"
        }
    }

    private val risky = setOf("untrusted_app", "untrusted_app_25", "untrusted_app_27", "untrusted_app_29", "untrusted_app_30",
        "untrusted_app_32", "isolated_app", "ephemeral_app", "shell")

    fun finding(text: String): Finding? {
        val ds = parse(text)
        if (ds.isEmpty()) return null
        val te = rules(ds)
        val mg = rules(ds, magisk = true)
        val comms = ds.map { it.comm }.filter { it.isNotBlank() }.distinct().take(6)
        val enforcing = ds.count { !it.permissive }
        val warn = ds.map { it.src }.distinct().filter { it in risky || it.startsWith("untrusted_app") }
        val why = buildString {
            append(tr("${ds.size} رفض SELinux", "${ds.size} SELinux denials"))
            if (comms.isNotEmpty()) append(tr(" من: ${comms.joinToString("، ")}", " from: ${comms.joinToString(", ")}"))
            append(". ")
            append(if (enforcing > 0) tr("$enforcing منهم اتمنعوا فعلاً (permissive=0).", "$enforcing of them were actually blocked (permissive=0).") else tr("كلهم permissive=1: اتسجلوا بس ومااتمنعوش.", "All are permissive=1: logged only, not blocked."))
        }
        val fix = buildString {
            append(tr("القواعد تحت (${te.size}) متجمعة بنفس طريقة audit2allow. للـ ROM حطها في ملف .te بتاع الـ domain، ولـ Magisk/KernelSU module حطها في sepolicy.rule. ", "The rules below (${te.size}) are grouped the same way audit2allow does. For a ROM, put them in the domain's .te file; for a Magisk/KernelSU module, put them in sepolicy.rule. "))
            append(tr("القواعد دي بتفتح الصلاحية زي ما هي: راجعها، والأحسن تدّي الملف type خاص بيه بدل ما توسّع صلاحية domain عام.", "These rules grant the access as-is: review them, and it's better to give the file its own type instead of widening a generic domain's access."))
            if (warn.isNotEmpty()) append(tr(" ⚠ فيه قواعد لـ ${warn.joinToString("، ")}: ماتفتحش صلاحيات للتطبيقات العادية، ده ثغرة أمنية وغالباً هيخالف neverallow.", "⚠ There are rules for ${warn.joinToString(", ")}: don't grant permissions to regular apps, it's a security hole and likely violates neverallow."))
        }
        val trace = buildString {
            appendLine("# .te")
            te.forEach { appendLine(it) }
            appendLine()
            appendLine("# Magisk / KernelSU: sepolicy.rule")
            mg.forEach { appendLine(it) }
        }.trimEnd()
        return Finding(
            "SELinux → sepolicy", tr("${te.size} قاعدة allow", "${te.size} allow rules"), te.take(40).joinToString("\n"), why, fix, null, trace,
            count = ds.size, severity = SEV_SYSTEM,
        )
    }
}
