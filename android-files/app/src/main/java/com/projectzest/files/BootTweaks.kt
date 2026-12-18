package com.projectzest.files

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Seventh batch of roadmap ideas: 4 performance profiles, 64 boot.img and ramdisk viewer,
 * 48 convert an app to a system app (systemless Magisk module), 21 boot animation and fonts,
 * 17 app data browser (the SQLite session itself is in AppDataDb.kt because it needs Android classes).
 * Everything here works on plain text, bytes or files, so BootTweaksToolsTest covers it on a normal JVM.
 */

// ============================================================================ 4: performance profiles
object PerfProfile {
    const val BOOT_SCRIPT = "/data/adb/service.d/zest-perf.sh"
    const val CPU_DIR = "/sys/devices/system/cpu/cpufreq"
    const val MAX_PROFILES = 20

    data class Cpu(
        val policy: String, val governor: String, val governors: List<String>,
        val min: Long, val max: Long, val hwMin: Long, val hwMax: Long, val freqs: List<Long>,
    )

    data class Sched(val current: String, val available: List<String>)

    data class State(
        val cpus: List<Cpu>, val swappiness: Int?, val cachePressure: Int?,
        val io: Map<String, Sched>, val zramSize: Long?, val zramAlgo: String?,
    )

    data class CpuSet(val governor: String, val min: Long, val max: Long)

    /** [io] is an I/O scheduler name applied to every block device that offers it; null leaves it alone. */
    data class Profile(val name: String, val cpu: Map<String, CpuSet>, val swappiness: Int?, val cachePressure: Int?, val io: String?)

    data class Cmd(val path: String, val value: String)

    private val POLICY = Regex("""^policy[0-9]{1,3}$""")
    private val WORD = Regex("""^[A-Za-z0-9_.-]{1,40}$""")
    private val DEV = Regex("""^[A-Za-z0-9_-]{1,30}$""")
    private val NAME = Regex("""^[A-Za-z0-9 _.-]{1,30}$""")

    val SCRIPT: String = sh(
        """
        for p in $CPU_DIR/policy*; do [ -d "§p" ] || continue; n=§{p##*/}
        echo "CPU|§n|§(cat §p/scaling_governor 2>/dev/null)|§(cat §p/scaling_available_governors 2>/dev/null)|§(cat §p/scaling_min_freq 2>/dev/null)|§(cat §p/scaling_max_freq 2>/dev/null)|§(cat §p/cpuinfo_min_freq 2>/dev/null)|§(cat §p/cpuinfo_max_freq 2>/dev/null)|§(cat §p/scaling_available_frequencies 2>/dev/null)"
        done
        echo "VM|swappiness|§(cat /proc/sys/vm/swappiness 2>/dev/null)"
        echo "VM|vfs_cache_pressure|§(cat /proc/sys/vm/vfs_cache_pressure 2>/dev/null)"
        for q in /sys/block/*/queue/scheduler; do [ -e "§q" ] || continue; d=§{q%/queue/scheduler}; d=§{d##*/}
        case "§d" in loop*|ram*|zram*) continue;; esac
        echo "IO|§d|§(cat §q 2>/dev/null)"
        done
        echo "ZRAM|§(cat /sys/block/zram0/disksize 2>/dev/null)|§(cat /sys/block/zram0/comp_algorithm 2>/dev/null)"
        true
        """.trimIndent(),
    )

    private fun words(s: String) = s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    fun parse(text: String): State {
        val cpus = ArrayList<Cpu>()
        var swap: Int? = null
        var cache: Int? = null
        val io = LinkedHashMap<String, Sched>()
        var zs: Long? = null
        var za: String? = null
        for (line in text.lineSequence()) {
            val p = line.trim().split('|')
            when (p.firstOrNull()) {
                "CPU" -> if (p.size >= 8 && POLICY.matches(p[1])) {
                    val min = p[4].trim().toLongOrNull()
                    val max = p[5].trim().toLongOrNull()
                    val hwMin = p[6].trim().toLongOrNull()
                    val hwMax = p[7].trim().toLongOrNull()
                    val gov = p[2].trim()
                    if (min != null && max != null && hwMin != null && hwMax != null && gov.isNotEmpty()) {
                        val freqs = words(p.getOrElse(8) { "" }).mapNotNull { it.toLongOrNull() }.sorted()
                        cpus.add(Cpu(p[1], gov, words(p[3]), min, max, hwMin, hwMax, freqs))
                    }
                }
                "VM" -> if (p.size >= 3) {
                    val v = p[2].trim().toIntOrNull()
                    if (p[1] == "swappiness") swap = v else if (p[1] == "vfs_cache_pressure") cache = v
                }
                "IO" -> if (p.size >= 3 && DEV.matches(p[1])) {
                    val toks = words(p[2])
                    val cur = toks.firstOrNull { it.startsWith("[") && it.endsWith("]") }?.trim('[', ']')
                    val avail = toks.map { it.trim('[', ']') }.filter { it.isNotEmpty() }
                    if (cur != null && avail.isNotEmpty()) io[p[1]] = Sched(cur, avail)
                }
                "ZRAM" -> if (p.size >= 3) {
                    zs = p[1].trim().toLongOrNull()
                    za = p[2].trim().ifEmpty { null }
                }
            }
        }
        return State(cpus.sortedBy { it.policy.removePrefix("policy").toInt() }, swap, cache, io, zs, za)
    }

    /** Closest allowed frequency to [target]: the biggest one not above it, or the smallest one. */
    fun snap(target: Long, c: Cpu): Long {
        val t = target.coerceIn(c.hwMin, c.hwMax)
        if (c.freqs.isEmpty()) return t
        return c.freqs.lastOrNull { it <= t } ?: c.freqs.first()
    }

    fun fromState(name: String, s: State) = Profile(
        name,
        s.cpus.associate { it.policy to CpuSet(it.governor, it.min, it.max) },
        s.swappiness, s.cachePressure, null,
    )

    /** Three starting points built from what this phone really offers. */
    fun presets(s: State): List<Profile> {
        fun cpus(gov: (Cpu) -> String, min: (Cpu) -> Long, max: (Cpu) -> Long) =
            s.cpus.associate { it.policy to CpuSet(gov(it), min(it), max(it)) }
        val perf = { c: Cpu -> if ("performance" in c.governors) "performance" else c.governor }
        return listOf(
            Profile("Battery saver", cpus({ it.governor }, { snap(it.hwMin, it) }, { snap(it.hwMax * 65 / 100, it) }), 100, 100, null),
            Profile("Balanced", cpus({ it.governor }, { snap(it.hwMin, it) }, { snap(it.hwMax, it) }), 60, 100, null),
            Profile("Performance", cpus(perf, { snap(it.hwMax * 50 / 100, it) }, { snap(it.hwMax, it) }), 40, 50, null),
        ).map { it.copy(cpu = it.cpu.filterValues { c -> c.min <= c.max }) }
    }

    /** Problems that make a profile unsafe for this phone (empty = fine). Every value is checked against the lists read from the kernel. */
    fun validate(p: Profile, s: State): List<String> {
        val out = ArrayList<String>()
        if (!NAME.matches(p.name)) out.add(tr("Name: 1 to 30 letters, digits, space . _ -", "الاسم: من 1 لـ 30 حرف أو رقم أو مسافة . _ -"))
        for ((pol, set) in p.cpu) {
            val c = s.cpus.firstOrNull { it.policy == pol }
            when {
                c == null -> out.add(tr("$pol does not exist on this phone", "$pol مش موجود على الجهاز ده"))
                !WORD.matches(set.governor) || set.governor !in c.governors -> out.add(tr("$pol: governor ${set.governor} is not available", "$pol: الـ governor ${set.governor} مش متاح"))
                set.min > set.max -> out.add(tr("$pol: minimum is above maximum", "$pol: الحد الأدنى أعلى من الأقصى"))
                set.min < c.hwMin || set.max > c.hwMax -> out.add(tr("$pol: frequency outside ${c.hwMin}..${c.hwMax}", "$pol: التردد برا ${c.hwMin}..${c.hwMax}"))
                c.freqs.isNotEmpty() && (set.min !in c.freqs || set.max !in c.freqs) -> out.add(tr("$pol: frequency is not in the allowed list", "$pol: التردد مش في القايمة المسموحة"))
            }
        }
        if (p.swappiness != null && p.swappiness !in 0..200) out.add(tr("swappiness must be 0 to 200", "swappiness لازم من 0 لـ 200"))
        if (p.cachePressure != null && p.cachePressure !in 1..1000) out.add(tr("vfs_cache_pressure must be 1 to 1000", "vfs_cache_pressure لازم من 1 لـ 1000"))
        if (p.io != null && (!WORD.matches(p.io) || s.io.values.none { p.io in it.available })) out.add(tr("I/O scheduler ${p.io} is not offered by any disk", "الـ I/O scheduler ${p.io} مش متاح في أي قرص"))
        if (p.cpu.isEmpty() && p.swappiness == null && p.cachePressure == null && p.io == null) out.add(tr("The profile changes nothing", "البروفايل مش بيغيّر حاجة"))
        return out
    }

    /** Writes in a safe order: minimum goes to the hardware floor first so a lower maximum is never refused. Call [validate] first. */
    fun commands(p: Profile, s: State): List<Cmd> {
        val out = ArrayList<Cmd>()
        for ((pol, set) in p.cpu) {
            val c = s.cpus.firstOrNull { it.policy == pol } ?: continue
            val d = "$CPU_DIR/$pol"
            out.add(Cmd("$d/scaling_governor", set.governor))
            out.add(Cmd("$d/scaling_min_freq", c.hwMin.toString()))
            out.add(Cmd("$d/scaling_max_freq", set.max.toString()))
            out.add(Cmd("$d/scaling_min_freq", set.min.toString()))
        }
        p.swappiness?.let { out.add(Cmd("/proc/sys/vm/swappiness", it.toString())) }
        p.cachePressure?.let { out.add(Cmd("/proc/sys/vm/vfs_cache_pressure", it.toString())) }
        if (p.io != null) for ((dev, sc) in s.io) if (p.io in sc.available) out.add(Cmd("/sys/block/$dev/queue/scheduler", p.io))
        return out
    }

    private fun line(c: Cmd) = "echo ${Shell.q(c.value)} > ${Shell.q(c.path)} 2>/dev/null || echo ${Shell.q("FAIL " + c.path)}"

    fun script(cmds: List<Cmd>): String = if (cmds.isEmpty()) "true" else cmds.joinToString("\n") { line(it) } + "\ntrue"

    /** Lines that start with FAIL in the script output. */
    fun failures(out: String): List<String> = out.lineSequence().map { it.trim() }.filter { it.startsWith("FAIL ") }.map { it.removePrefix("FAIL ") }.toList()

    fun bootScript(name: String, cmds: List<Cmd>): String = sh(
        "#!/system/bin/sh\n# Zest Files performance profile: ${name.filter { it.isLetterOrDigit() || it in " _.-" }.trim()}\n" +
            "(\nwhile [ \"§(getprop sys.boot_completed)\" != \"1\" ]; do sleep 2; done\nsleep 15\n" +
            cmds.joinToString("\n") { line(it) } + "\n) &\n",
    )

    // ---- saved profiles: "[name]" then "cpu policy0 governor min max", "vm swappiness 60", "vm vfs_cache_pressure 100", "io scheduler"
    fun serialize(list: List<Profile>): String = list.joinToString("\n") { p ->
        buildString {
            appendLine("[${p.name}]")
            for ((pol, c) in p.cpu) appendLine("cpu $pol ${c.governor} ${c.min} ${c.max}")
            p.swappiness?.let { appendLine("vm swappiness $it") }
            p.cachePressure?.let { appendLine("vm vfs_cache_pressure $it") }
            p.io?.let { appendLine("io $it") }
        }
    }

    fun parseProfiles(text: String): List<Profile> {
        val out = ArrayList<Profile>()
        var name: String? = null
        var cpu = LinkedHashMap<String, CpuSet>()
        var swap: Int? = null
        var cache: Int? = null
        var io: String? = null
        fun flush() {
            val n = name ?: return
            if (NAME.matches(n)) out.add(Profile(n, cpu, swap, cache, io))
        }
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            if (l.startsWith("[") && l.endsWith("]")) {
                flush()
                name = l.substring(1, l.length - 1)
                cpu = LinkedHashMap(); swap = null; cache = null; io = null
                continue
            }
            val t = l.split(' ')
            when {
                t[0] == "cpu" && t.size == 5 && POLICY.matches(t[1]) -> {
                    val mn = t[3].toLongOrNull(); val mx = t[4].toLongOrNull()
                    if (mn != null && mx != null && WORD.matches(t[2])) cpu[t[1]] = CpuSet(t[2], mn, mx)
                }
                t[0] == "vm" && t.size == 3 && t[1] == "swappiness" -> swap = t[2].toIntOrNull()
                t[0] == "vm" && t.size == 3 && t[1] == "vfs_cache_pressure" -> cache = t[2].toIntOrNull()
                t[0] == "io" && t.size == 2 && WORD.matches(t[1]) -> io = t[1]
            }
        }
        flush()
        return out.take(MAX_PROFILES)
    }

    fun readState(): State = parse(Shell.run(SCRIPT, true).out)

    fun apply(p: Profile, s: State): List<String> {
        val bad = validate(p, s)
        if (bad.isNotEmpty()) return bad
        return failures(Shell.run(script(commands(p, s)), true).out).map { tr("Kernel refused $it", "الكيرنل رفض $it") }
    }

    /** Applies the profile at every boot (service.d script). null = done, otherwise the error text. */
    fun saveBoot(p: Profile, s: State, cacheDir: File): String? {
        val bad = validate(p, s)
        if (bad.isNotEmpty()) return bad.first()
        val tmp = File.createTempFile("perf", ".sh", cacheDir)
        return try {
            tmp.writeText(bootScript(p.name, commands(p, s)))
            Shell.run("mkdir -p /data/adb/service.d && cp -f ${Shell.q(tmp.path)} $BOOT_SCRIPT && chmod 755 $BOOT_SCRIPT", true).errText()
        } catch (e: Exception) {
            e.message ?: "error"
        } finally {
            tmp.delete()
        }
    }

    fun removeBoot(): String? = Shell.run("rm -f $BOOT_SCRIPT", true).errText()

    /** Name of the profile that is applied at boot, or null when there is none. */
    fun bootName(): String? = Shell.run("sed -n 2p $BOOT_SCRIPT 2>/dev/null", true).out.trim().removePrefix("# Zest Files performance profile:").trim().ifEmpty { null }
}

// ============================================================================ 64: boot.img and ramdisk viewer
object BootImg {
    const val MAX_RAMDISK = 128 * 1024 * 1024
    const val MAX_VIEW = 512 * 1024

    class Info(
        val version: Int, val kernelSize: Long, val ramdiskSize: Long, val secondSize: Long, val pageSize: Int,
        val osVersion: String, val osPatch: String, val name: String, val cmdline: String,
        val dtbSize: Long, val recoveryDtboSize: Long, val signatureSize: Long,
        val kernelOffset: Long, val ramdiskOffset: Long,
    ) {
        val end: Long get() = ramdiskOffset + ramdiskSize
    }

    private fun u32(b: ByteArray, o: Int): Long =
        if (o < 0 || o + 4 > b.size) 0L else (b[o].toLong() and 0xFF) or ((b[o + 1].toLong() and 0xFF) shl 8) or
            ((b[o + 2].toLong() and 0xFF) shl 16) or ((b[o + 3].toLong() and 0xFF) shl 24)

    private fun u64(b: ByteArray, o: Int): Long = u32(b, o) or (u32(b, o + 4) shl 32)

    private fun cstr(b: ByteArray, o: Int, max: Int): String {
        val end = minOf(b.size, o + max)
        var e = o
        while (e < end && b[e].toInt() != 0) e++
        return String(b, o, maxOf(0, e - o), Charsets.ISO_8859_1).filter { it.code in 32..126 || it == '\n' }
    }

    fun align(x: Long, a: Long): Long = (x + a - 1) / a * a

    private fun osVersion(v: Long): Pair<String, String> {
        if (v == 0L) return "" to ""
        val ver = v shr 11
        val patch = v and 0x7FF
        val ver3 = "${(ver shr 14) and 0x7F}.${(ver shr 7) and 0x7F}.${ver and 0x7F}"
        val year = (patch shr 4) + 2000
        val month = patch and 0xF
        return ver3 to (if (month in 1..12 && year in 2000..2099) "%04d-%02d".format(year, month.toInt()) else "")
    }

    /** Reads the header of a boot image (versions 0 to 4). Needs at least the first 1660 bytes. */
    fun parse(b: ByteArray): Info {
        if (b.size < 1660) throw IllegalArgumentException(tr("Too small to be a boot image", "الملف صغير أوي ومش boot image"))
        if (String(b, 0, 8, Charsets.ISO_8859_1) != "ANDROID!") throw IllegalArgumentException(tr("Not an Android boot image (no ANDROID! magic)", "مش boot image (مفيش ANDROID! في الأول)"))
        val ver = u32(b, 40).toInt()
        if (ver !in 0..4) throw IllegalArgumentException(tr("Unsupported header version $ver", "إصدار الترويسة $ver مش مدعوم"))
        val kernel = u32(b, 8)
        if (ver >= 3) {
            val ramdisk = u32(b, 12)
            val (osv, osp) = osVersion(u32(b, 16))
            val page = 4096L
            val kOff = page
            val rOff = kOff + align(kernel, page)
            val sig = if (ver == 4) u32(b, 1580) else 0L
            return Info(ver, kernel, ramdisk, 0, 4096, osv, osp, "", cstr(b, 44, 1536), 0, 0, sig, kOff, rOff)
        }
        val ramdisk = u32(b, 16)
        val second = u32(b, 24)
        val page = u32(b, 36)
        if (page < 2048 || page > 65536 || (page and (page - 1)) != 0L) throw IllegalArgumentException(tr("Bad page size $page", "حجم الصفحة غلط $page"))
        val (osv, osp) = osVersion(u32(b, 44))
        val dtbo = if (ver >= 1) u32(b, 1632) else 0L
        val dtb = if (ver >= 2) u32(b, 1648) else 0L
        val kOff = page
        val rOff = kOff + align(kernel, page)
        val cmd = cstr(b, 64, 512) + cstr(b, 608, 1024)
        return Info(ver, kernel, ramdisk, second, page.toInt(), osv, osp, cstr(b, 48, 16), cmd, dtb, dtbo, 0, kOff, rOff)
    }

    /** null when the sizes fit inside a file of [length] bytes, otherwise what is wrong. */
    fun sizeProblem(i: Info, length: Long): String? = when {
        i.ramdiskSize <= 0 -> tr("This image has no ramdisk (A/B or vendor_boot devices keep it elsewhere)", "الصورة دي مفيهاش ramdisk (أجهزة A/B أو vendor_boot بتحطه في مكان تاني)")
        i.ramdiskSize > MAX_RAMDISK -> tr("Ramdisk is too big to open here", "الـ ramdisk كبير أوي ومش هيتفتح هنا")
        i.end > length -> tr("The file is shorter than its header says (cut or damaged)", "الملف أقصر من اللي الترويسة بتقوله (مقطوع أو بايظ)")
        else -> null
    }

    // ---- decompression
    private class Buf(val limit: Int) {
        var a = ByteArray(1 shl 20)
        var n = 0
        fun ensure(extra: Int) {
            if (extra < 0 || n.toLong() + extra > limit) throw IOException("too_big")
            if (n + extra > a.size) a = a.copyOf(maxOf(a.size * 2L, (n + extra).toLong()).coerceAtMost(limit.toLong()).toInt())
        }
        fun bytes(): ByteArray = a.copyOf(n)
    }

    private fun lz4Block(src: ByteArray, from: Int, end: Int, out: Buf) {
        var i = from
        while (i < end) {
            val token = src[i++].toInt() and 0xFF
            var lit = token ushr 4
            if (lit == 15) while (true) {
                if (i >= end) throw IOException("lz4")
                val s = src[i++].toInt() and 0xFF
                lit += s
                if (s != 255) break
            }
            if (lit < 0 || i + lit > end) throw IOException("lz4")
            out.ensure(lit)
            System.arraycopy(src, i, out.a, out.n, lit)
            out.n += lit
            i += lit
            if (i >= end) break
            if (i + 2 > end) throw IOException("lz4")
            val off = (src[i].toInt() and 0xFF) or ((src[i + 1].toInt() and 0xFF) shl 8)
            i += 2
            if (off == 0 || off > out.n) throw IOException("lz4")
            var ml = token and 15
            if (ml == 15) while (true) {
                if (i >= end) throw IOException("lz4")
                val s = src[i++].toInt() and 0xFF
                ml += s
                if (s != 255) break
            }
            ml += 4
            out.ensure(ml)
            val from2 = out.n - off
            for (k in 0 until ml) out.a[out.n + k] = out.a[from2 + k]
            out.n += ml
        }
    }

    private fun lz4Legacy(d: ByteArray, limit: Int): ByteArray {
        val out = Buf(limit)
        var pos = 4
        while (pos + 4 <= d.size) {
            val size = u32(d, pos)
            pos += 4
            if (size == 0x184C2102L) continue            // concatenated stream
            if (size <= 0 || pos + size > d.size) throw IOException("lz4")
            lz4Block(d, pos, (pos + size).toInt(), out)
            pos += size.toInt()
        }
        return out.bytes()
    }

    private fun lz4Frame(d: ByteArray, limit: Int): ByteArray {
        val flg = d[4].toInt() and 0xFF
        if ((flg shr 6) != 1) throw IOException("lz4")
        val blockSum = (flg shr 4) and 1 == 1
        var pos = 6
        if ((flg shr 3) and 1 == 1) pos += 8
        if (flg and 1 == 1) pos += 4
        pos += 1
        val out = Buf(limit)
        while (pos + 4 <= d.size) {
            val raw = u32(d, pos)
            pos += 4
            if (raw == 0L) break
            val plain = raw and 0x80000000L != 0L
            val size = (raw and 0x7FFFFFFFL).toInt()
            if (size < 0 || pos + size > d.size) throw IOException("lz4")
            if (plain) { out.ensure(size); System.arraycopy(d, pos, out.a, out.n, size); out.n += size }
            else lz4Block(d, pos, pos + size, out)
            pos += size + if (blockSum) 4 else 0
        }
        return out.bytes()
    }

    private fun gunzip(d: ByteArray, limit: Int): ByteArray {
        val out = Buf(limit)
        GZIPInputStream(ByteArrayInputStream(d)).use { z ->
            while (true) {
                out.ensure(65536)
                val r = z.read(out.a, out.n, 65536)
                if (r < 0) break
                out.n += r
            }
        }
        return out.bytes()
    }

    private fun starts(d: ByteArray, vararg m: Int) = d.size >= m.size && m.indices.all { (d[it].toInt() and 0xFF) == m[it] }

    /** Returns the raw cpio archive of a ramdisk (gzip, lz4 or already plain). */
    fun decompress(d: ByteArray, limit: Int = MAX_RAMDISK): ByteArray = try {
        when {
            starts(d, 0x1f, 0x8b) -> gunzip(d, limit)
            starts(d, 0x02, 0x21, 0x4c, 0x18) -> lz4Legacy(d, limit)
            starts(d, 0x04, 0x22, 0x4d, 0x18) -> lz4Frame(d, limit)
            starts(d, '0'.code, '7'.code, '0'.code, '7'.code, '0'.code) -> d
            starts(d, 0xFD, '7'.code, 'z'.code, 'X'.code, 'Z'.code) -> throw IllegalArgumentException(tr("Ramdisk is xz compressed (not supported yet)", "الـ ramdisk مضغوط xz (مش مدعوم لسه)"))
            starts(d, 'B'.code, 'Z'.code, 'h'.code) -> throw IllegalArgumentException(tr("Ramdisk is bzip2 compressed (not supported yet)", "الـ ramdisk مضغوط bzip2 (مش مدعوم لسه)"))
            else -> throw IllegalArgumentException(tr("Unknown ramdisk format", "صيغة الـ ramdisk مش معروفة"))
        }
    } catch (e: IllegalArgumentException) {
        throw e
    } catch (e: IOException) {
        throw IllegalArgumentException(if (e.message == "too_big") tr("Ramdisk expands to more than 128 MB", "الـ ramdisk بيتفك لأكتر من 128 ميجا") else tr("Ramdisk is damaged", "الـ ramdisk بايظ"))
    }

    // ---- cpio (newc)
    class Entry(val name: String, val mode: Int, val size: Int, val dataOff: Int) {
        val isDir: Boolean get() = (mode and 0xF000) == 0x4000
        val isLink: Boolean get() = (mode and 0xF000) == 0xA000
        val isFile: Boolean get() = (mode and 0xF000) == 0x8000
        val perm: String get() = Integer.toOctalString(mode and 0xFFF).padStart(3, '0')
    }

    private fun isNewc(d: ByteArray, p: Int): Boolean =
        String(d, p, 5, Charsets.ISO_8859_1) == "07070" && (d[p + 5] == '1'.code.toByte() || d[p + 5] == '2'.code.toByte())

    private fun hex(d: ByteArray, o: Int): Long = String(d, o, 8, Charsets.ISO_8859_1).toLongOrNull(16) ?: throw IOException("cpio")

    fun cpio(d: ByteArray): List<Entry> {
        val out = ArrayList<Entry>()
        var pos = 0
        var complete = false
        try {
            while (pos + 110 <= d.size) {
                if (!isNewc(d, pos)) break
                val mode = hex(d, pos + 6 + 8).toInt()
                val size = hex(d, pos + 6 + 8 * 6)
                val nameLen = hex(d, pos + 6 + 8 * 11).toInt()
                if (nameLen < 1 || pos + 110 + nameLen > d.size || size < 0 || size > Int.MAX_VALUE) throw IOException("cpio")
                val name = String(d, pos + 110, nameLen - 1, Charsets.UTF_8)
                if (name == "TRAILER!!!") { complete = true; break }
                val dataOff = align(pos + 110L + nameLen, 4).toInt()
                if (dataOff + size > d.size) throw IOException("cpio")
                out.add(Entry(name.removePrefix("./"), mode, size.toInt(), dataOff))
                pos = align(dataOff + size, 4).toInt()
            }
            if (!complete && out.isNotEmpty()) throw IOException("cpio")      // cut off before the end marker
        } catch (e: IOException) {
            throw IllegalArgumentException(tr("Ramdisk archive is damaged", "أرشيف الـ ramdisk بايظ"))
        }
        if (out.isEmpty()) throw IllegalArgumentException(tr("No files found in the ramdisk", "مفيش ملفات في الـ ramdisk"))
        return out
    }

    fun looksText(d: ByteArray, from: Int, len: Int): Boolean {
        val n = minOf(len, 4096)
        if (n == 0) return true
        var odd = 0
        for (i in from until from + n) {
            val c = d[i].toInt() and 0xFF
            if (c == 0) return false
            if (c < 9 || (c in 14..31) || c == 127) odd++
        }
        return odd * 20 <= n
    }

    /** Text to show for one ramdisk entry. */
    fun content(d: ByteArray, e: Entry): String = when {
        e.isDir -> tr("(folder)", "(مجلد)")
        e.isLink -> "-> " + String(d, e.dataOff, e.size, Charsets.UTF_8)
        !e.isFile -> tr("(device or special file)", "(ملف جهاز أو خاص)")
        looksText(d, e.dataOff, e.size) -> String(d, e.dataOff, minOf(e.size, MAX_VIEW), Charsets.UTF_8) +
            if (e.size > MAX_VIEW) "\n\n" + tr("... cut at 512 KB", "... مقطوع عند 512 كيلوبايت") else ""
        else -> tr("(binary file, ${e.size} bytes)", "(ملف ثنائي، ${e.size} بايت)")
    }

    /** Files people usually open first sort to the top. */
    fun interesting(name: String): Boolean {
        val n = name.substringAfterLast('/')
        return n.endsWith(".rc") || n.startsWith("fstab") || n == "default.prop" || n == "prop.default" || n.endsWith(".prop") || n == "init" || n.endsWith("sepolicy") || n.startsWith("plat_")
    }

    fun sortedEntries(list: List<Entry>): List<Entry> =
        list.filter { !it.isDir }.sortedWith(compareByDescending<Entry> { interesting(it.name) }.thenBy { it.name })

    /** Safe single file name for saving an entry next to your other files. */
    fun saveName(entryName: String): String = entryName.replace('/', '_').filter { it.isLetterOrDigit() || it in "._-" }.ifEmpty { "file" }.take(100)

    /** Reads [len] bytes at [off]: straight from a file, or through `dd` as root (block devices, protected folders). */
    fun readRange(path: String, off: Long, len: Int, root: Boolean, cacheDir: File): ByteArray? {
        if (len < 0 || off < 0) return null
        val f = File(path)
        if (f.isFile && f.canRead()) return try {
            RandomAccessFile(f, "r").use { r ->
                if (off >= r.length()) return@use null
                val buf = ByteArray(minOf(len.toLong(), r.length() - off).toInt())
                r.seek(off); r.readFully(buf); buf
            }
        } catch (e: IOException) { null }
        if (!root) return null
        val tmp = File(cacheDir, "bootrange_${System.nanoTime()}")
        return try {
            val bs = 512L
            val skip = off / bs
            val lead = (off - skip * bs).toInt()
            val count = (lead + len + bs - 1) / bs
            val r = Shell.run("dd if=${Shell.q(path)} of=${Shell.q(tmp.path)} bs=512 skip=$skip count=$count 2>/dev/null && chmod 644 ${Shell.q(tmp.path)}", true)
            if (!r.ok || !tmp.exists()) null else tmp.readBytes().let { if (it.size < lead) null else it.copyOfRange(lead, minOf(it.size, lead + len)) }
        } catch (e: Exception) { null } finally { tmp.delete() }
    }

    class Loaded(val info: Info, val cpio: ByteArray, val entries: List<Entry>)

    /** Reads, checks and unpacks (in memory) the ramdisk of an image. Never writes anything. */
    fun load(path: String, root: Boolean, cacheDir: File): Result<Loaded> = try {
        val head = readRange(path, 0, 4096, root, cacheDir) ?: throw IllegalArgumentException(tr("Cannot read $path", "مقدرتش أقرا $path"))
        val info = parse(head)
        val length = fileLength(path, root)
        sizeProblem(info, if (length > 0) length else Long.MAX_VALUE)?.let { throw IllegalArgumentException(it) }
        val raw = readRange(path, info.ramdiskOffset, info.ramdiskSize.toInt(), root, cacheDir)
        if (raw == null || raw.size.toLong() != info.ramdiskSize) throw IllegalArgumentException(tr("Cannot read the ramdisk part", "مقدرتش أقرا جزء الـ ramdisk"))
        val plain = decompress(raw)
        Result.success(Loaded(info, plain, cpio(plain)))
    } catch (e: IllegalArgumentException) {
        Result.failure(e)
    } catch (e: OutOfMemoryError) {
        Result.failure(IllegalArgumentException(tr("Not enough memory to open this ramdisk", "الذاكرة مش كفاية لفتح الـ ramdisk")))
    }

    private fun fileLength(path: String, root: Boolean): Long {
        val f = File(path)
        if (f.isFile) return f.length()
        if (!root) return -1
        // block device: blockdev gives the size in bytes
        return Shell.run("blockdev --getsize64 ${Shell.q(path)} 2>/dev/null || stat -c %s ${Shell.q(path)}", true).out.trim().toLongOrNull() ?: -1
    }
}

// ============================================================================ 48: convert an app to a system app
object SysApp {
    private val PKG = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$""")
    private val PERM = Regex("""^android\.permission\.[A-Za-z0-9_.]+$""")

    /** Source key used for the generated permissions file inside the zip builder. */
    const val XML_SRC = "/zest-generated/privapp-permissions.xml"

    fun validPkg(p: String) = p.length <= 100 && PKG.matches(p)

    fun moduleId(pkg: String): String = ("zestsys-$pkg").take(40).trimEnd('.', '-')

    fun dir(priv: Boolean) = if (priv) "/system/priv-app" else "/system/app"

    fun xmlDest(pkg: String) = "/system/etc/permissions/privapp-permissions-$pkg.xml"

    /** Only framework permissions are listed: they are the ones that need an allow-list entry. */
    fun platformPerms(requested: List<String>): List<String> = requested.map { it.trim() }.filter { PERM.matches(it) }.distinct().sorted()

    fun privappXml(pkg: String, perms: List<String>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("<permissions>")
        appendLine("""    <privapp-permissions package="$pkg">""")
        platformPerms(perms).forEach { appendLine("""        <permission name="$it"/>""") }
        appendLine("    </privapp-permissions>")
        appendLine("</permissions>")
    }

    fun srcKey(i: Int) = "/zest-src/$i.apk"

    /** [apks] are the real source paths (base first or named base.apk). The base is stored as pkg.apk, splits keep their name. */
    fun entries(pkg: String, apks: List<String>, priv: Boolean, withXml: Boolean): List<ZipBuild.Entry> {
        val base = apks.firstOrNull { it.substringAfterLast('/') == "base.apk" } ?: apks.firstOrNull()
        val out = ArrayList<ZipBuild.Entry>()
        // the real paths of installed apps hold characters (~ =) the zip builder refuses, so each APK gets a plain key
        for ((i, a) in apks.withIndex()) {
            val file = if (a == base) "$pkg.apk" else a.substringAfterLast('/')
            out.add(ZipBuild.Entry(srcKey(i), "${dir(priv)}/$pkg/$file"))
        }
        if (priv && withXml) out.add(ZipBuild.Entry(XML_SRC, xmlDest(pkg)))
        return out
    }

    fun meta(pkg: String, label: String, priv: Boolean): ZipBuild.Meta {
        val clean = label.filter { it !in "\"$`\\'\n\r" }.trim().take(50).ifEmpty { pkg }
        return ZipBuild.Meta(moduleId(pkg), "System app: $clean", "1.0", 1, "Zile", "Systemless ${if (priv) "priv-app" else "app"}: $pkg")
    }

    /** Things the person should know before flashing. Empty list = nothing special. */
    fun warnings(pkg: String, alreadySystem: Boolean, splits: Boolean, priv: Boolean, sdk: Int, perms: Int): List<String> {
        val w = ArrayList<String>()
        if (alreadySystem) w.add(tr("This app is already a system app", "التطبيق ده تطبيق نظام أصلًا"))
        if (splits) w.add(tr("The app has split APKs: all of them are copied into the same folder.", "التطبيق فيه splits: كلهم بيتنسخوا لنفس المجلد."))
        if (priv && sdk >= 28) w.add(tr(
            "Android 9+ refuses to boot if a priv-app asks for a privileged permission that is not allow-listed. The permissions file below is generated from the app's own permission list; keep it ticked.",
            "أندرويد 9+ مش بيقوم لو priv-app طلب صلاحية مميّزة مش في قايمة السماح. ملف الصلاحيات تحت متولّد من صلاحيات التطبيق نفسه، سيبه متعلّم.",
        ))
        if (perms > 0 && priv) w.add(tr("$perms framework permissions will be allow-listed.", "$perms صلاحية من الإطار هتتحط في قايمة السماح."))
        w.add(tr("Uninstall the normal (data) copy first, or the system copy stays hidden behind it. Keep a way to disable the module from recovery.", "اعمل uninstall للنسخة العادية الأول وإلا النسخة بتاعة النظام هتفضل مستخبية وراها. وخلّي عندك طريقة تعطّل الموديول من الريكفري."))
        return w
    }

    fun build(pkg: String, label: String, apks: List<String>, priv: Boolean, perms: List<String>, open: (String) -> java.io.InputStream?, out: java.io.OutputStream): List<String> {
        if (!validPkg(pkg)) return listOf(tr("Bad package name", "اسم الباكدج غلط"))
        val withXml = priv && platformPerms(perms).isNotEmpty()
        val xml = privappXml(pkg, perms).toByteArray()
        val gen: (String) -> java.io.InputStream? = { key ->
            if (key == XML_SRC) ByteArrayInputStream(xml)
            else apks.indices.firstOrNull { srcKey(it) == key }?.let { open(apks[it]) }
        }
        return ZipBuild.build(ZipBuild.Kind.MAGISK, meta(pkg, label, priv), entries(pkg, apks, priv, withXml), gen, out)
    }
}

// ============================================================================ 21: boot animation and fonts
object BootAnim {
    data class Part(val type: Char, val count: Int, val pause: Int, val folder: String)
    data class Desc(val width: Int, val height: Int, val fps: Int, val parts: List<Part>)
    data class ZEntry(val name: String, val stored: Boolean, val size: Long)

    const val MAX_ZIP = 120L * 1024 * 1024
    private val FRAME = Regex("""(?i)\.(png|jpe?g)$""")

    fun parseDesc(text: String): Desc {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
        val head = lines.firstOrNull()?.split(Regex("\\s+")) ?: throw IllegalArgumentException(tr("desc.txt is empty", "desc.txt فاضي"))
        val w = head.getOrNull(0)?.toIntOrNull()
        val h = head.getOrNull(1)?.toIntOrNull()
        val fps = head.getOrNull(2)?.toIntOrNull()
        if (w == null || h == null || fps == null || w !in 1..8192 || h !in 1..8192 || fps !in 1..120)
            throw IllegalArgumentException(tr("First line of desc.txt must be: WIDTH HEIGHT FPS", "أول سطر في desc.txt لازم يكون: العرض الارتفاع FPS"))
        val parts = ArrayList<Part>()
        for (l in lines.drop(1)) {
            val t = l.split(Regex("\\s+"))
            if (t.size >= 4 && t[0].length == 1 && t[0][0] in "pcf") {
                val c = t[1].toIntOrNull(); val p = t[2].toIntOrNull()
                if (c != null && p != null && c >= 0 && p >= 0 && t[3].none { it == '/' || it == '\\' } && t[3] != "..") parts.add(Part(t[0][0], c, p, t[3]))
            }
        }
        if (parts.isEmpty()) throw IllegalArgumentException(tr("desc.txt has no animation parts (lines like: p 1 0 part0)", "desc.txt مفيهوش أجزاء (سطور زي: p 1 0 part0)"))
        return Desc(w, h, fps, parts)
    }

    /** Frame entries of one folder, in play order (Android sorts them by name). */
    fun frames(entries: List<ZEntry>, folder: String): List<String> =
        entries.map { it.name }.filter { it.startsWith("$folder/") && it.count { c -> c == '/' } == 1 && FRAME.containsMatchIn(it) }.sorted()

    class Report(val problems: List<String>, val warnings: List<String>)

    fun check(entries: List<ZEntry>, descText: String?): Report {
        val p = ArrayList<String>()
        val w = ArrayList<String>()
        if (descText == null) {
            p.add(tr("desc.txt is missing at the top of the zip", "desc.txt مش موجود في أول الـ zip"))
        } else try {
            val d = parseDesc(descText)
            for (part in d.parts) if (frames(entries, part.folder).isEmpty()) p.add(tr("Folder ${part.folder} has no png/jpg frames", "المجلد ${part.folder} مفيهوش صور png/jpg"))
            if (d.fps > 60) w.add(tr("FPS above 60 is not useful", "FPS فوق 60 مالوش لازمة"))
        } catch (e: IllegalArgumentException) {
            p.add(e.message ?: "desc.txt")
        }
        if (entries.any { !it.stored && !it.name.endsWith("/") }) p.add(tr("Some files are compressed. bootanimation.zip must be stored without compression: use \"Fix compression\".", "فيه ملفات مضغوطة. bootanimation.zip لازم يكون بدون ضغط: استخدم \"صلّح الضغط\"."))
        if (entries.sumOf { it.size } > 60L * 1024 * 1024) w.add(tr("Over 60 MB of frames: it can slow the boot", "أكتر من 60 ميجا صور: ممكن تبطّأ الإقلاع"))
        return Report(p, w)
    }

    fun list(f: File): List<ZEntry> = ZipFile(f).use { z -> z.entries().asSequence().map { ZEntry(it.name, it.method == ZipEntry.STORED, it.size) }.toList() }

    fun readDesc(f: File): String? = ZipFile(f).use { z -> z.getEntry("desc.txt")?.let { e -> z.getInputStream(e).bufferedReader().readText().take(20_000) } }

    /** Copies the zip with every file stored (no compression), which is what Android's boot animation player needs. */
    fun repackStored(src: File, dst: File) {
        ZipFile(src).use { z ->
            ZipOutputStream(dst.outputStream().buffered()).use { out ->
                for (e in z.entries()) {
                    if (e.isDirectory || e.name.startsWith("__MACOSX") || e.name.substringAfterLast('/').startsWith(".")) continue
                    val ne = ZipEntry(e.name)
                    ne.method = ZipEntry.STORED
                    ne.size = e.size
                    ne.compressedSize = e.size
                    ne.crc = e.crc
                    out.putNextEntry(ne)
                    z.getInputStream(e).use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
    }

    /** Where the player looks first: /product/media on Android 10+ when it already has one, otherwise /system/media. */
    fun target(productHasOne: Boolean) = if (productHasOne) "/product/media/bootanimation.zip" else "/system/media/bootanimation.zip"

    const val SRC = "/zest-src/bootanimation.zip"

    fun meta() = ZipBuild.Meta("zest-bootanim", "Zest boot animation", "1.0", 1, "Zile", "Custom boot animation")

    fun buildModule(source: File, target: String, out: java.io.OutputStream): List<String> =
        ZipBuild.build(ZipBuild.Kind.MAGISK, meta(), listOf(ZipBuild.Entry(SRC, target)), { if (it == SRC) source.inputStream() else null }, out)
}

object FontMod {
    const val SRC = "/zest-src/font.ttf"
    private val TARGET = Regex("""^[A-Za-z0-9_-]{1,60}\.(ttf|otf)$""")

    /** TrueType, OpenType, or a collection. */
    fun isFont(head: ByteArray): Boolean {
        if (head.size < 4) return false
        val s = String(head, 0, 4, Charsets.ISO_8859_1)
        return s == "OTTO" || s == "true" || s == "ttcf" || (head[0].toInt() == 0 && head[1].toInt() == 1 && head[2].toInt() == 0 && head[3].toInt() == 0)
    }

    fun validTarget(name: String, installed: List<String>) = TARGET.matches(name) && name in installed

    /** Fonts worth replacing: the default sans family. */
    fun candidates(installed: List<String>): List<String> = installed.filter { TARGET.matches(it) && (it.startsWith("Roboto") || it.startsWith("GoogleSans") || it.startsWith("NotoSans-") || it.startsWith("DroidSans")) }.sorted()

    fun meta(target: String) = ZipBuild.Meta("zest-font", "Zest font ($target)", "1.0", 1, "Zile", "Replaces /system/fonts/$target")

    fun buildModule(source: File, target: String, installed: List<String>, out: java.io.OutputStream): List<String> {
        if (!validTarget(target, installed)) return listOf(tr("Pick one of the fonts installed on the phone", "اختار واحد من الخطوط اللي على الجهاز"))
        val head = ByteArray(4).also { h -> source.inputStream().use { it.read(h) } }
        if (!isFont(head)) return listOf(tr("This is not a ttf / otf font file", "الملف ده مش خط ttf / otf"))
        return ZipBuild.build(ZipBuild.Kind.MAGISK, meta(target), listOf(ZipBuild.Entry(SRC, "/system/fonts/$target")), { if (it == SRC) source.inputStream() else null }, out)
    }
}

// ============================================================================ 17: app data browser (pure helpers)
object AppData {
    const val ROOT = "/data/data"
    const val WRITE_OK = "ZEST_WRITE_OK"
    private val PKG = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$""")
    private val FILE = Regex("""^[A-Za-z0-9_.@+-]{1,120}$""")

    fun validPkg(p: String) = p.length <= 100 && PKG.matches(p)

    fun validFile(n: String) = FILE.matches(n) && n != "." && n != ".."

    fun parsePkgs(text: String): List<String> = text.lineSequence().map { it.trim() }.filter { validPkg(it) }.distinct().sorted().toList()

    /** Database files only: the -wal, -shm and -journal helpers are not listed. */
    fun parseDbs(text: String): List<String> = text.lineSequence().map { it.trim() }
        .filter { validFile(it) && !it.endsWith("-wal") && !it.endsWith("-shm") && !it.endsWith("-journal") }.distinct().sorted().toList()

    fun parseFiles(text: String): List<String> = text.lineSequence().map { it.trim() }.filter { validFile(it) }.distinct().sorted().toList()

    fun ls(pkg: String, sub: String): String =
        if (!validPkg(pkg) || sub !in setOf("databases", "shared_prefs")) "" else Shell.run("ls -1 ${Shell.q("$ROOT/$pkg/$sub")} 2>/dev/null", true).out

    /** Package folders of the installed apps. Tries several ways, because ROMs differ (symlinked /data/data, odd ls, user 0 path). */
    fun packages(): List<String> {
        val attempts = listOf(
            "ls -1 $ROOT/ 2>/dev/null",
            "ls -1 /data/user/0/ 2>/dev/null",
            "cd $ROOT/ 2>/dev/null && for d in *; do echo \"\$d\"; done",
            "find $ROOT/ -mindepth 1 -maxdepth 1 2>/dev/null | sed 's#.*/##'",
            "pm list packages 2>/dev/null | sed 's/^package://'",
        )
        for (c in attempts) {
            val l = parsePkgs(Shell.run(c, true).out)
            if (l.isNotEmpty()) return l
        }
        return emptyList()
    }

    /** What root says about /data/data, shown when the list comes back empty. */
    fun diagnose(): String {
        val r = Shell.run("id 2>&1; ls -ld $ROOT /data/user/0 2>&1; ls $ROOT/ 2>&1 | head -5", true)
        return (r.out + r.err).trim().ifEmpty { "(no answer from root)" }
    }

    fun isSqliteHeader(head: ByteArray): Boolean = head.size >= 16 && String(head, 0, 15, Charsets.ISO_8859_1) == "SQLite format 3" && head[15].toInt() == 0

    fun quote(ident: String) = "\"" + ident.replace("\"", "\"\"") + "\""

    fun pageSql(table: String, limit: Int, offset: Int, rowid: Boolean) =
        "SELECT ${if (rowid) "rowid AS _zrid, " else ""}* FROM ${quote(table)} LIMIT ${limit.coerceIn(1, 500)} OFFSET ${offset.coerceAtLeast(0)}"

    fun updateSql(table: String, column: String) = "UPDATE ${quote(table)} SET ${quote(column)} = ? WHERE rowid = ?"

    /** Keeps the cell's type: a number stays a number when the new text is still a number. */
    fun parseValue(input: String, current: Any?): Any? = when (current) {
        is Long -> input.trim().toLongOrNull() ?: input
        is Double -> input.trim().toDoubleOrNull() ?: input
        else -> input
    }

    fun show(v: Any?): String = when (v) {
        null -> "NULL"
        is ByteArray -> "[blob ${v.size} bytes]"
        else -> v.toString()
    }

    fun backupPath(base: String, pkg: String, db: String, stamp: String) = "$base/ZestFiles/AppDataBackups/$pkg/$db.$stamp"

    /** Root script that puts an edited copy back: stops the app, keeps a backup, copies, drops stale WAL files, restores owner / mode / SELinux label. */
    fun writeBackScript(pkg: String, db: String, edited: String, backup: String): String {
        val orig = "$ROOT/$pkg/databases/$db"
        val o = Shell.q(orig)
        return sh(
            "am force-stop ${Shell.q(pkg)}; " +
                "u=§(stat -c %u:%g $o) && m=§(stat -c %a $o) && " +
                "mkdir -p ${Shell.q(backup.substringBeforeLast('/'))} && cp -f $o ${Shell.q(backup)} && " +
                "cp -f ${Shell.q(edited)} $o && rm -f ${Shell.q("$orig-wal")} ${Shell.q("$orig-shm")} ${Shell.q("$orig-journal")} && " +
                "chown §u $o && chmod §m $o && { restorecon $o 2>/dev/null; echo $WRITE_OK; }",
        )
    }
}
