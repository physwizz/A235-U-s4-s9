package com.projectzest.log

import android.content.Context

/**
 * كل حاجة محتاجة root بتعدّي من هنا (Magisk / KernelSU / APatch أو أي su).
 * وضع الروت (enabled) بيتحفظ في الإعدادات، ولما يبقى مفعّل:
 *  - قراءة logcat واللوج الحي والمراقبة في الخلفية بيشتغلوا بـ su (من غير READ_LOGS ومن غير نافذة موافقة أندرويد 13+).
 *  - DropBox بيتقرا من /data/system/dropbox مباشرة لو الـ API رجّع فاضي.
 *  - أسباب الإنهاء بتجيب كل التطبيقات (dumpsys activity exit-info) مش التطبيق ده بس.
 * أزرار ANR وTombstones والكيرنل بتستخدم su على طول.
 * كل الدوال هنا blocking: اندهها من Dispatchers.IO.
 */
object Root {
    private const val PREF = "root_mode"

    @Volatile var enabled = false
        private set

    fun init(ctx: Context) {
        enabled = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean(PREF, false)
    }

    fun setEnabled(ctx: Context, v: Boolean) {
        enabled = v
        ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putBoolean(PREF, v).apply()
    }

    /** بيطلب su (أول مرة بتظهر نافذة Magisk/KernelSU) وبيتأكد إن uid=0. مهلة طويلة عشان المستخدم يلحق يوافق. */
    fun check(): Boolean = run("id", 4000, 30_000)?.contains("uid=0") == true

    /**
     * بيشغّل أمر shell كـ root ويرجّع الخرج (stdout + stderr، وآخره لو أكبر من max).
     * null = مفيش su أو اتقفل/اترفض. العملية بتتقتل بعد timeoutMs عشان ما تعلقش.
     */
    fun run(cmd: String, max: Int = MAX_CHARS, timeoutMs: Long = 60_000): String? {
        val p = spawn(cmd) ?: return null
        val killer = Thread {
            try { Thread.sleep(timeoutMs); p.destroy() } catch (e: InterruptedException) { }
        }.apply { isDaemon = true; start() }
        return try {
            val t = Io.readText(p.inputStream, max).text
            p.waitFor()
            t
        } catch (e: Exception) { null } finally { killer.interrupt() }
    }

    /** بيفتح أمر root ويسيب الخرج للي بيقراه (اللوج الحي). exec عشان logcat ياخد مكان الـ shell. */
    fun spawn(cmd: String): Process? = try {
        ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start().also { it.outputStream.close() }
    } catch (e: Exception) { null }

    /** بيقرا ملف (bytes) كـ root. null لو مش موجود أو أكبر من max. */
    fun readFile(path: String, max: Int = 4 * 1024 * 1024): ByteArray? = try {
        val p = ProcessBuilder("su", "-c", "cat ${quote(path)}").start()
        p.outputStream.close()
        val b = Io.readBytes(p.inputStream, max)
        if (b == null) { p.destroy(); null }
        else { p.waitFor(); b.takeIf { it.isNotEmpty() && p.exitValue() == 0 } }
    } catch (e: Exception) { null }

    /** آخر n ملفات (الأحدث الأول) بتطابق glob، كل ملف بعد سطر \"=== path\". */
    fun catLatest(glob: String, n: Int, exclude: String = ""): String? {
        val skip = if (exclude.isBlank()) "" else " | grep -v ${quote(exclude)}"
        return run("for f in \$(ls -t $glob 2>/dev/null$skip | head -$n); do echo \"=== \$f\"; cat \"\$f\"; echo; done")
    }

    /** بيدّي التطبيق صلاحية READ_LOGS نهائياً (زي أمر adb). محتاجة إعادة فتح التطبيق عشان تتطبق على logcat. */
    fun grantReadLogs(pkg: String): Boolean =
        run("pm grant ${quote(pkg)} android.permission.READ_LOGS && echo OK", 2000)?.contains("OK") == true

    fun quote(s: String) = "'" + s.replace("'", "'\\''") + "'"

    // ---------------- bugreport ----------------
    /** نتيجة bugreportz: path للـ zip، أو error. */
    class BugreportResult(val path: String?, val error: String?)

    /**
     * بيشغّل bugreportz (بياخد دقيقة لـ 3) ويبلّغ التقدّم (0..100). المهلة 10 دقايق.
     * الـ zip بيفضل على الجهاز (المسار في النتيجة) لو حبيت تبعته لحد.
     */
    fun bugreport(onProgress: (Int) -> Unit): BugreportResult {
        val p = spawn("bugreportz -p") ?: return BugreportResult(null, tr("مفيش su.", "No su."))
        bugProc = p
        val killer = Thread {
            try { Thread.sleep(10 * 60_000L); p.destroy() } catch (e: InterruptedException) { }
        }.apply { isDaemon = true; start() }
        var path: String? = null
        var err: String? = null
        val last = StringBuilder()
        try {
            p.inputStream.bufferedReader().useLines { ls ->
                for (l in ls) {
                    when {
                        l.startsWith("PROGRESS:") -> {
                            val (a, b) = l.removePrefix("PROGRESS:").split('/').map { it.trim().toLongOrNull() ?: 0L } + listOf(0L, 0L)
                            if (b > 0) onProgress((a * 100 / b).toInt().coerceIn(0, 100))
                        }
                        l.startsWith("OK:") -> path = l.removePrefix("OK:").trim()
                        l.startsWith("FAIL:") -> err = l.removePrefix("FAIL:").trim()
                        else -> if (last.length < 300) last.append(l).append(' ')
                    }
                }
            }
            p.waitFor()
        } catch (e: Exception) { err = err ?: e.message } finally { killer.interrupt(); bugProc = null }
        return if (path != null) BugreportResult(path, null)
        else BugreportResult(null, err ?: last.toString().trim().ifBlank { tr("bugreportz ماطلّعش ملف (اتقفل أو الطلب اترفض).", "bugreportz didn't produce a file (it was killed or the request was denied).") })
    }

    @Volatile private var bugProc: Process? = null

    /** بيوقّف bugreportz الشغّال دلوقتي (لو فيه). */
    fun cancelBugreport() { bugProc?.destroy() }

    /** بيقرا الـ zip كـ root ويطلّع الأقسام المهمة. */
    fun readBugreport(path: String): String? {
        val p = spawn("cat ${quote(path)}") ?: return null
        return try { Bugreport.readZip(p.inputStream) } catch (e: Exception) { null } finally { p.destroy() }
    }

    // ---------------- أكشن على التطبيق اللي وقع ----------------
    /** package name حقيقي (فيه نقطة) ومش النظام نفسه. اسم العملية زي com.foo:remote بيتشال منه الجزء بعد : */
    fun actionablePkg(pkg: String, self: String): String? {
        val p = pkg.substringBefore(':').trim()
        if (!Regex("""^[A-Za-z][\w]*(\.[A-Za-z0-9_]+)+$""").matches(p)) return null
        if (p == self || p == "android") return null
        return p
    }

    fun forceStop(pkg: String): Boolean = run("am force-stop ${quote(pkg)} && echo OK", 2000)?.contains("OK") == true

    /** بيمسح cache وcode_cache لكل المستخدمين + الكاش الخارجي. البيانات نفسها مابتتلمسش. */
    fun clearCache(pkg: String): Boolean {
        val q = quote(pkg)
        val sh = "for d in /data/user/*/$q /data/user_de/*/$q /data/media/*/Android/data/$q; do " +
            "[ -d \"\$d\" ] && rm -rf \"\$d\"/cache/* \"\$d\"/code_cache/*; done; echo OK"
        return run(sh, 2000)?.contains("OK") == true
    }

    /** زي "مسح البيانات" من الإعدادات: كل بيانات التطبيق بتتمسح. */
    fun clearData(pkg: String): Boolean = run("pm clear ${quote(pkg)}", 2000)?.contains("Success") == true
}
