package com.projectzest.files

import java.util.Locale

// ============================================================================ 75 (rest): display saturation
/**
 * Saturation through SurfaceFlinger: `service call SurfaceFlinger 1022 f <value>`.
 * 1.0 = normal, 0 = grayscale, above 1 = stronger colours. The value is lost at reboot unless the boot script is saved.
 * Some ROMs (One UI included) may ignore the call or reset it when the screen mode changes: the result is best effort.
 */
object Saturation {
    const val MIN = 0f
    const val MAX = 2f
    const val NORMAL = 1f
    const val BOOT_SCRIPT = "/data/adb/service.d/zest-saturation.sh"

    val presets: List<Pair<String, Float>> get() = listOf(
        tr("Grayscale", "رمادي") to 0f,
        tr("Soft", "هادي") to 0.8f,
        tr("Normal", "عادي") to 1f,
        tr("Vivid", "زاهي") to 1.25f,
        tr("Very vivid", "زاهي جدًا") to 1.5f,
    )

    fun clamp(v: Float): Float = if (v.isNaN()) NORMAL else v.coerceIn(MIN, MAX)

    /** The number as sh will see it: always a dot, two decimals, never an exponent. */
    fun fmt(v: Float): String = String.format(Locale.US, "%.2f", clamp(v))

    fun command(v: Float): String = "service call SurfaceFlinger 1022 f ${fmt(v)}"

    /** A successful `service call` prints a Parcel. An exception or an unknown transaction does not. */
    fun succeeded(r: ShellResult): Boolean = r.ok && r.out.contains("Parcel(") && !r.out.contains("Exception", true)

    fun apply(v: Float): String? {
        val r = Shell.run(command(v), true)
        return if (succeeded(r)) null else (r.err.ifBlank { r.out }.ifBlank { "exit ${r.code}" }).trim().lines().first()
    }

    fun bootScript(v: Float): String = sh(
        "#!/system/bin/sh\n# Zest Files saturation: ${fmt(v)}\n" +
            "(\nwhile [ \"§(getprop sys.boot_completed)\" != \"1\" ]; do sleep 2; done\nsleep 10\n${command(v)} >/dev/null 2>&1\n) &\n",
    )

    /** The value stored in the boot script, or null when there is none / it is unreadable. */
    fun parseBootValue(text: String): Float? =
        Regex("""^# Zest Files saturation: (\d+\.\d+)\s*$""", RegexOption.MULTILINE).find(text)?.groupValues?.get(1)?.toFloatOrNull()?.let { clamp(it) }

    fun readBoot(): Float? = Shell.run("cat $BOOT_SCRIPT 2>/dev/null", true).takeIf { it.ok }?.let { parseBootValue(it.out) }

    fun saveBoot(v: Float): String? {
        // the script text only contains digits and a fixed command, so it is passed through printf with the script quoted
        val body = bootScript(v)
        return Shell.run("mkdir -p /data/adb/service.d && printf '%s' ${Shell.q(body)} > $BOOT_SCRIPT && chmod 755 $BOOT_SCRIPT", true).errText()
    }

    fun removeBoot(): String? = Shell.run("rm -f $BOOT_SCRIPT", true).errText()
}

// ============================================================================ 55: floating performance monitor
/** Pure helpers for the overlay service: parsers and the text it shows. */
object FloatMon {
    const val PREFS = "state"
    const val K_CPU = "fm_cpu"
    const val K_RAM = "fm_ram"
    const val K_TEMP = "fm_temp"
    const val K_FPS = "fm_fps"
    const val INTERVAL_MS = 2000L
    const val LAYER_REFRESH_TICKS = 5

    data class Opts(val cpu: Boolean, val ram: Boolean, val temp: Boolean, val fps: Boolean, val root: Boolean)

    data class CpuTimes(val total: Long, val idle: Long)

    /** First line of /proc/stat: "cpu  user nice system idle iowait irq softirq steal ...". */
    fun parseCpu(text: String): CpuTimes? {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("cpu ") } ?: return null
        val n = line.split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (n.size < 4) return null
        return CpuTimes(n.take(8).sum(), n[3] + n.getOrElse(4) { 0L })
    }

    /** CPU use in percent between two readings, null when nothing moved. */
    fun cpuPercent(a: CpuTimes?, b: CpuTimes?): Int? {
        if (a == null || b == null) return null
        val dt = b.total - a.total
        if (dt <= 0) return null
        val busy = dt - (b.idle - a.idle)
        return ((busy * 100.0) / dt).toInt().coerceIn(0, 100)
    }

    /** Package of the focused window from `dumpsys window` lines (mCurrentFocus first, mFocusedApp as fallback). */
    fun focusPackage(text: String): String? {
        val a = Regex("""mCurrentFocus=Window\{\S+ \S+ ([A-Za-z0-9_.]+)/""").find(text)?.groupValues?.get(1)
        if (a != null) return a
        return Regex("""mFocusedApp=.*? ([A-Za-z0-9_.]+)/""").find(text)?.groupValues?.get(1)
    }

    /** Picks the layer name to measure. Games and video draw in a SurfaceView, so that one wins over the activity layer. */
    fun pickLayer(list: String, pkg: String): String? {
        val names = list.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        names.firstOrNull { it.startsWith("SurfaceView - $pkg/") && it.endsWith("#0") }?.let { return it }
        return names.firstOrNull { it.startsWith("$pkg/") && it.endsWith("#0") }
            ?: names.firstOrNull { it.startsWith("$pkg/") }
    }

    /** A layer name goes into a shell command, so only the characters real layer names use are accepted. */
    fun layerOk(name: String): Boolean = name.isNotEmpty() && name.length <= 200 && name.all { it.isLetterOrDigit() || it in "._/#$ -:" }

    /**
     * Frames per second from `dumpsys SurfaceFlinger --latency <layer>`: the first line is the refresh period,
     * then rows of three timestamps (desired, actual present, ready). Frames in the last second are counted.
     */
    fun parseFps(text: String): Int? {
        val times = text.lineSequence().drop(1).mapNotNull { l ->
            val p = l.trim().split(Regex("\\s+"))
            if (p.size < 3) null else p[1].toLongOrNull()
        }.filter { it > 0L && it != Long.MAX_VALUE }.toList()
        if (times.size < 2) return null
        val last = times.max()
        val win = times.filter { it > last - 1_000_000_000L }.sorted()
        if (win.size < 2) return 0
        val span = win.last() - win.first()
        if (span <= 0) return null
        return Math.round((win.size - 1) * 1e9 / span).toInt().coerceIn(0, 240)
    }

    /** Hottest "cpu"-like thermal zone in °C from lines "type|raw". Raw is milli-degrees on most kernels, degrees on some. */
    fun parseCpuTemp(text: String): Double? {
        val vals = text.lineSequence().mapNotNull { l ->
            val i = l.indexOf('|')
            if (i < 0) return@mapNotNull null
            val type = l.substring(0, i).lowercase()
            if (!(type.contains("cpu") || type.contains("soc") || type.contains("tsens") || type.contains("big") || type.contains("little"))) return@mapNotNull null
            val raw = l.substring(i + 1).trim().toLongOrNull() ?: return@mapNotNull null
            val c = if (raw >= 1000 || raw <= -1000) raw / 1000.0 else raw.toDouble()
            if (c in 1.0..130.0) c else null
        }.toList()
        return vals.maxOrNull()
    }

    /** Battery temperature from the sticky battery intent: tenths of a degree. */
    fun batteryTemp(tenths: Int): Double? = if (tenths in 1..1500) tenths / 10.0 else null

    /** Splits script output on lines like "@@NAME". */
    fun sections(out: String): Map<String, String> {
        val m = LinkedHashMap<String, StringBuilder>()
        var cur: StringBuilder? = null
        for (l in out.lines()) {
            if (l.startsWith("@@")) { cur = StringBuilder().also { m[l.substring(2).trim()] = it } }
            else cur?.appendLine(l)
        }
        return m.mapValues { it.value.toString() }
    }

    /** One root call per tick for everything that needs root. [layer] is null until a layer has been found. */
    fun script(o: Opts, layer: String?): String = buildString {
        if (!o.root) return@buildString
        if (o.cpu) append("echo @@CPU; head -n 1 /proc/stat\n")
        if (o.temp) append(sh("echo @@THERM; for z in /sys/class/thermal/thermal_zone*; do echo \"§(cat §z/type 2>/dev/null)|§(cat §z/temp 2>/dev/null)\"; done\n"))
        if (o.fps && layer != null && layerOk(layer)) append("echo @@FPS; dumpsys SurfaceFlinger --latency ${Shell.q(layer)} 2>/dev/null\n")
    }

    /** Separate, heavier call that only runs every few ticks: which layer is on screen. */
    const val FIND_SCRIPT = "echo @@FOCUS; dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp'\necho @@LAYERS; dumpsys SurfaceFlinger --list 2>/dev/null\n"

    data class Snap(val cpu: Int?, val usedMb: Long?, val totalMb: Long?, val tempC: Double?, val fps: Int?)

    fun line(o: Opts, s: Snap): String {
        val parts = ArrayList<String>()
        if (o.fps) parts.add("FPS " + (s.fps?.toString() ?: "-"))
        if (o.cpu) parts.add("CPU " + (s.cpu?.let { "$it%" } ?: "-"))
        if (o.ram) parts.add("RAM " + if (s.usedMb != null && s.totalMb != null) String.format(Locale.US, "%.1f/%.1f GB", s.usedMb / 1024.0, s.totalMb / 1024.0) else "-")
        if (o.temp) parts.add(s.tempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "-")
        return parts.joinToString("\n")
    }
}
