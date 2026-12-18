package com.projectzest.log

/** Maps R8/ProGuard obfuscated stack frames back to original names using mapping.txt. */
class Retrace(lines: Sequence<String>) {
    /** للاختبارات ولنصوص صغيرة. */
    constructor(mapping: String) : this(mapping.lineSequence())

    private class M(val s: Int, val e: Int, val name: String, val os: Int)

    private val classes = HashMap<String, String>()
    private val methods = HashMap<String, MutableList<M>>()

    val classCount: Int get() = classes.size

    init {
        var cur: String? = null
        val clsRe = Regex("""^(\S+) -> (\S+):$""")
        val memRe = Regex("""^(?:(\d+):(\d+):)?\S+\s+([\w$<>]+)\(.*?\)(?::(\d+)(?::\d+)?)?\s+->\s+([\w$<>]+)$""")
        for (raw in lines) {
            if (raw.isBlank() || raw.startsWith("#")) continue
            if (!raw[0].isWhitespace()) {
                val m = clsRe.find(raw.trim())
                if (m != null) {
                    classes[m.groupValues[2]] = m.groupValues[1]
                    cur = m.groupValues[2]
                }
                continue
            }
            val c = cur ?: continue
            val m = memRe.find(raw.trim()) ?: continue
            val g = m.groupValues
            methods.getOrPut("$c#${g[5]}") { mutableListOf() } +=
                M(g[1].toIntOrNull() ?: -1, g[2].toIntOrNull() ?: -1, g[3], g[4].toIntOrNull() ?: -1)
        }
    }

    private val frameRe = Regex("""at\s+([\w$.]+)\.([\w$<>]+)\(([^():]*)(?::(\d+))?\)""")
    private val tokRe = Regex("""[A-Za-z_][\w$]*(?:\.[A-Za-z_$][\w$]*)+""")

    fun apply(text: String): String =
        if (classes.isEmpty()) text else text.lineSequence().joinToString("\n") { line(it) }

    private fun line(line: String): String {
        val l = frameRe.replace(line) { m ->
            val oc = m.groupValues[1]
            val om = m.groupValues[2]
            val file = m.groupValues[3]
            val ln = m.groupValues[4].toIntOrNull()
            val cls = classes[oc] ?: return@replace m.value
            val cand = methods["$oc#$om"].orEmpty()
            val hit = (if (ln != null) cand.firstOrNull { it.s >= 0 && ln in it.s..it.e } else null) ?: cand.firstOrNull()
            val name = hit?.name ?: om
            val ln2 = if (ln != null && hit != null && hit.os >= 0 && hit.s >= 0) hit.os + (ln - hit.s) else ln
            val f = if (file.isEmpty() || file == "Unknown Source") cls.substringAfterLast('.') + ".java" else file
            "at $cls.$name($f${if (ln2 != null) ":$ln2" else ""})"
        }
        return tokRe.replace(l) { classes[it.value] ?: it.value }
    }
}
