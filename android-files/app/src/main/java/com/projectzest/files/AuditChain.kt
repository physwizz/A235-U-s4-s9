package com.projectzest.files

import java.security.MessageDigest

/**
 * Tamper evidence for the audit log. Every line ends with ` ~<16 hex>`, the first 16 hex digits of
 * MAC(previous tag + "\n" + the line without its tag). Edit, delete or insert a line in the middle and every tag after it stops
 * matching. A separate "head" file keeps the newest tag, so cutting lines off the end shows too.
 *
 * With the Keystore HMAC key (see [AuditKey]) the tags cannot be recomputed by someone who only has the file (or root and the
 * file); with the SHA-256 fallback they can, so the fallback only catches careless edits. The scheme is stored in the head.
 *
 * Plain JVM logic: covered by AuditChainTest.
 */
/** Computes the tag bytes of a line (HMAC with the Keystore key, or plain SHA-256). */
typealias AuditMac = (ByteArray) -> ByteArray

object AuditChain {
    const val GENESIS = "0000000000000000"
    private const val SEP = " ~"
    private const val ANCHOR = "#anchor "

    val sha256: AuditMac = { MessageDigest.getInstance("SHA-256").digest(it) }

    fun tag(mac: AuditMac, prev: String, line: String): String =
        mac((prev + "\n" + line).toByteArray(Charsets.UTF_8)).joinToString("") { String.format("%02x", it) }.take(16)

    fun seal(mac: AuditMac, prev: String, line: String): String = line + SEP + tag(mac, prev, line)

    private val HEX16 = Regex("^[0-9a-f]{16}$")

    /** (line, tag) or null for a line that carries no valid tag. */
    fun split(l: String): Pair<String, String>? {
        val i = l.lastIndexOf(SEP)
        if (i < 0) return null
        val t = l.substring(i + SEP.length)
        return if (HEX16.matches(t)) l.substring(0, i) to t else null
    }

    fun isAnchor(l: String) = l.startsWith(ANCHOR) && HEX16.matches(l.removePrefix(ANCHOR))
    fun anchorLine(tag: String) = ANCHOR + tag

    /** The line as shown on screen: no tag, and anchors are hidden (null). */
    fun display(l: String): String? = if (isAnchor(l)) null else (split(l)?.first ?: l)

    /** Tag the next line has to be chained to: the newest tag in [lines], or [GENESIS]. */
    fun lastTag(lines: List<String>): String {
        for (l in lines.asReversed()) {
            split(l)?.let { return it.second }
            if (isAnchor(l)) return l.removePrefix(ANCHOR)
        }
        return GENESIS
    }

    /** What to write when the log is cut down to its newest lines: the cut-off part is replaced by an anchor holding the last tag it had. */
    fun trim(all: List<String>, keep: Int): List<String> {
        if (all.size <= keep) return all
        val cut = all.size - keep
        val anchor = all.subList(0, cut).let { dropped -> lastTagOrNull(dropped) }
        val kept = all.subList(cut, all.size)
        return if (anchor != null && kept.firstOrNull()?.let { isAnchor(it) } != true) listOf(anchorLine(anchor)) + kept else kept
    }

    private fun lastTagOrNull(lines: List<String>): String? {
        for (l in lines.asReversed()) {
            split(l)?.let { return it.second }
            if (isAnchor(l)) return l.removePrefix(ANCHOR)
        }
        return null
    }

    sealed interface Verdict {
        /** Every tagged line matches. [chained] lines were checked, [legacy] older lines had no tag. */
        data class Ok(val chained: Int, val legacy: Int) : Verdict
        /** [line] (1-based, in file order) does not match what came before it: edited, inserted or its neighbour removed. */
        data class Broken(val line: Int) : Verdict
        /** The chain is fine but the newest tag is not the one saved in the head: lines were removed from the end. */
        data object TailCut : Verdict
        data object Empty : Verdict
    }

    /**
     * [lines] in file order. [head] is the newest tag saved by the app (null: not known, so the end is not checked).
     * Lines written before the chain existed (no tag, at the start) are counted as legacy and accepted;
     * an untagged line after the first tagged one is a break.
     */
    fun verify(lines: List<String>, head: String?, mac: AuditMac): Verdict {
        if (lines.isEmpty()) return Verdict.Empty
        var prev = GENESIS
        var started = false
        var chained = 0
        var legacy = 0
        lines.forEachIndexed { i, l ->
            if (isAnchor(l)) {
                if (i != 0) return Verdict.Broken(i + 1)
                prev = l.removePrefix(ANCHOR); started = true
                return@forEachIndexed
            }
            val s = split(l)
            if (s == null) {
                if (started) return Verdict.Broken(i + 1)
                legacy++
                return@forEachIndexed
            }
            if (tag(mac, prev, s.first) != s.second) return Verdict.Broken(i + 1)
            prev = s.second; started = true; chained++
        }
        if (head != null && started && head != prev) return Verdict.TailCut
        return Verdict.Ok(chained, legacy)
    }
}
