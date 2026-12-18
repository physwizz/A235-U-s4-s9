package com.projectzest.log

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * قارئ جداول رموز ELF (.symtab أو .dynsym) عشان نفك عنوان pc لاسم دالة جوه التطبيق من غير addr2line.
 * لازم تديله نسخة الـ .so اللي فيها symbols (unstripped) من الـ build.
 */
class ElfSymbols private constructor(
    private val addrs: LongArray,
    private val sizes: LongArray,
    private val names: Array<String>,
) {
    val count: Int get() = addrs.size

    /** بيرجّع "اسم_الدالة+0xOFF" أو null لو العنوان برّه أي دالة معروفة. */
    fun lookup(addr: Long): String? {
        if (addrs.isEmpty()) return null
        var lo = 0
        var hi = addrs.size - 1
        var best = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (addrs[mid] <= addr) { best = mid; lo = mid + 1 } else hi = mid - 1
        }
        if (best < 0) return null
        val off = addr - addrs[best]
        val ok = if (sizes[best] > 0) off < sizes[best] else off < 0x1000
        if (!ok) return null
        val n = Demangle.name(names[best])
        return if (off == 0L) n else n + "+0x" + java.lang.Long.toHexString(off)
    }

    companion object {
        fun parse(b: ByteArray): ElfSymbols? = try { parseUnsafe(b) } catch (e: RuntimeException) { null }

        private fun parseUnsafe(b: ByteArray): ElfSymbols? {
            if (b.size < 52 || b[0] != 0x7f.toByte() || b[1] != 'E'.code.toByte() || b[2] != 'L'.code.toByte() || b[3] != 'F'.code.toByte()) return null
            val is64 = b[4].toInt() == 2
            val bb = ByteBuffer.wrap(b).order(if (b[5].toInt() == 2) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN)
            val machine = bb.getShort(0x12).toInt() and 0xffff
            val shoff = if (is64) bb.getLong(0x28) else bb.getInt(0x20).toLong() and 0xffffffffL
            val shentsize = (bb.getShort(if (is64) 0x3A else 0x2E).toInt() and 0xffff)
            val shnum = (bb.getShort(if (is64) 0x3C else 0x30).toInt() and 0xffff)
            if (shoff <= 0 || shnum == 0) return null

            class Sh(val type: Int, val off: Long, val size: Long, val link: Int, val entsize: Long)
            val sh = (0 until shnum).map { k ->
                val o = (shoff + k.toLong() * shentsize).toInt()
                if (is64) Sh(bb.getInt(o + 4), bb.getLong(o + 24), bb.getLong(o + 32), bb.getInt(o + 40), bb.getLong(o + 56))
                else Sh(bb.getInt(o + 4), bb.getInt(o + 16).toLong() and 0xffffffffL, bb.getInt(o + 20).toLong() and 0xffffffffL,
                    bb.getInt(o + 24), bb.getInt(o + 36).toLong() and 0xffffffffL)
            }
            val symSh = sh.firstOrNull { it.type == 2 } ?: sh.firstOrNull { it.type == 11 } ?: return null
            val strSh = sh.getOrNull(symSh.link) ?: return null
            val ent = if (symSh.entsize > 0) symSh.entsize else if (is64) 24L else 16L
            val n = (symSh.size / ent).toInt()

            val va = ArrayList<Long>(n)
            val sz = ArrayList<Long>(n)
            val nm = ArrayList<Int>(n)
            for (k in 0 until n) {
                val o = (symSh.off + k * ent).toInt()
                val nameOff: Int; val info: Int; val shndx: Int; val value: Long; val size: Long
                if (is64) {
                    nameOff = bb.getInt(o); info = b[o + 4].toInt() and 0xff; shndx = bb.getShort(o + 6).toInt() and 0xffff
                    value = bb.getLong(o + 8); size = bb.getLong(o + 16)
                } else {
                    nameOff = bb.getInt(o); value = bb.getInt(o + 4).toLong() and 0xffffffffL
                    size = bb.getInt(o + 8).toLong() and 0xffffffffL
                    info = b[o + 12].toInt() and 0xff; shndx = bb.getShort(o + 14).toInt() and 0xffff
                }
                val type = info and 0xf
                if ((type == 2 || type == 10) && shndx != 0 && value != 0L) {
                    va += if (machine == 40) value and 1L.inv() else value   // ARM thumb bit
                    sz += size
                    nm += nameOff
                }
            }
            val order = va.indices.sortedBy { va[it] }
            val strBase = strSh.off.toInt()
            fun str(off: Int): String {
                var s = strBase + off
                val e0 = s
                while (s < b.size && b[s].toInt() != 0) s++
                return String(b, e0, s - e0, Charsets.UTF_8)
            }
            return ElfSymbols(
                LongArray(order.size) { va[order[it]] },
                LongArray(order.size) { sz[order[it]] },
                Array(order.size) { str(nm[order[it]]) },
            )
        }
    }
}

/** مجموعة مكتبات .so اتحمّلت: الاسم (basename) -> رموزها. */
class Symbolizer {
    private val libs = ConcurrentHashMap<String, ElfSymbols>()

    val libCount: Int get() = libs.size
    val symbolCount: Int get() = libs.values.sumOf { it.count }

    fun add(fileName: String, bytes: ByteArray): Boolean {
        val s = ElfSymbols.parse(bytes) ?: return false
        if (s.count == 0) return false
        libs[fileName.substringAfterLast('/')] = s
        return true
    }

    fun clear() = libs.clear()

    /** pcHex: قيمة pc من الـ backtrace (offset جوه المكتبة). */
    fun lookup(lib: String, pcHex: String): String? {
        val syms = libs[lib] ?: return null
        val pc = pcHex.toLongOrNull(16) ?: return null
        return syms.lookup(pc)
    }
}

/** demangler مبسّط لأسماء Itanium (دوال عادية وnamespaces وconstructors). غير المدعوم بيرجع كما هو. */
object Demangle {
    fun name(s: String): String {
        if (!s.startsWith("_Z")) return s
        return try { parse(s) ?: s } catch (e: RuntimeException) { s }
    }

    private fun parse(s: String): String? {
        var i = 2
        val parts = ArrayList<String>()
        fun ident(): Boolean {
            var n = 0
            if (i >= s.length || !s[i].isDigit()) return false
            while (i < s.length && s[i].isDigit()) { n = n * 10 + (s[i] - '0'); i++ }
            parts += s.substring(i, i + n); i += n
            return true
        }
        if (s.startsWith("St", i)) { parts += "std"; i += 2 }
        if (i < s.length && s[i] == 'N') {
            i++
            while (i < s.length && s[i] != 'E') {
                val c = s[i]
                when {
                    c == 'K' || c == 'V' || c == 'r' -> i++
                    c.isDigit() -> ident()
                    c == 'S' && s.startsWith("St", i) -> { parts += "std"; i += 2 }
                    c == 'C' && i + 1 < s.length && s[i + 1].isDigit() -> { parts += parts.last(); i += 2 }
                    c == 'D' && i + 1 < s.length && s[i + 1].isDigit() -> { parts += "~" + parts.last(); i += 2 }
                    else -> return null
                }
            }
        } else if (!ident()) return null
        return parts.joinToString("::") + "()"
    }
}
