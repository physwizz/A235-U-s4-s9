package com.projectzest.log

import android.content.Context
import androidx.compose.runtime.mutableLongStateOf
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** بيانات الـ Widget (محفوظة عشان تفضل بعد ما العملية تتقتل) + التسجيل في الملفات. */
/** أقصى عمر لملفات التسجيل قبل ما تتمسح تلقائياً (٧ أيام). */
const val RECORDING_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

object CrashBoard {
    private const val PREF = "board"
    @Volatile private var log: RotatingLog? = null

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    /**
     * بيزيد مع كل كراش جديد أو لما الكراشات تتعلّم إنها اتشافت، عشان الشاشة (الشارة وكارت آخر كراش)
     * تتحدّث فوراً وهي مفتوحة، مش بس لما تغيّر التبويب. الخدمة والشاشة في نفس العملية.
     */
    val tick = mutableLongStateOf(0L)
    fun poke() { tick.longValue++ }
    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /** نسخة واحدة بس عشان الكتابة والمسح ما يتخانقوش. */
    @Synchronized fun recording(ctx: Context): RotatingLog =
        log ?: RotatingLog(File(ctx.applicationContext.filesDir, "record")).also { log = it }

    fun recordEnabled(ctx: Context) = sp(ctx).getBoolean("record", false)
    fun setRecordEnabled(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("record", v).apply() }

    /** بيوصّل اللوج الحي بالـ Widget. تتنده من الشاشة والخدمة (أي حد فيهم ممكن يشغّل اللوج الحي). */
    fun attach(ctx: Context) {
        val app = ctx.applicationContext
        LiveLog.onCrash = { count(app, it) }
        LiveLog.onLatestCrash = { if (filter(app).allows(it.pkg)) save(app, it) }
    }

    @Synchronized private fun count(ctx: Context, pkg: String) {
        addEvent(ctx, pkg)   // الإحصائيات بتشمل المكتوم كمان
        if (!filter(ctx).allows(pkg)) return
        val s = sp(ctx)
        val d = DayCount(s.getString("day", "").orEmpty(), s.getInt("count", 0)).hit(today())
        s.edit().putString("day", d.day).putInt("count", d.count).putInt("unseen", s.getInt("unseen", 0) + 1).apply()
        CrashWidget.refresh(ctx)
        poke()
    }

    @Synchronized private fun save(ctx: Context, f: Finding) {
        sp(ctx).edit()
            .putString("last", History.findingsToJson(listOf(f)).toString())
            .putLong("lastAt", System.currentTimeMillis())
            .apply()
        CrashWidget.refresh(ctx)
        poke()
    }

    // ---------------- الفلتر والتشغيل التلقائي ----------------
    fun filter(ctx: Context): AppFilter {
        val s = sp(ctx)
        return AppFilter(AppFilter.parse(s.getString("only", "").orEmpty()), AppFilter.parse(s.getString("muted", "").orEmpty()))
    }

    fun setFilter(ctx: Context, f: AppFilter) {
        sp(ctx).edit().putString("only", f.only.joinToString("\n")).putString("muted", f.muted.joinToString("\n")).apply()
    }

    @Synchronized fun mute(ctx: Context, pkg: String) {
        val f = filter(ctx)
        if (pkg.isNotBlank()) setFilter(ctx, f.copy(muted = f.muted + pkg))
    }

    fun autoStart(ctx: Context) = sp(ctx).getBoolean("autostart", false)
    fun setAutoStart(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("autostart", v).apply() }

    // ---------------- الإحصائيات ----------------
    private fun statsFile(ctx: Context) = File(ctx.filesDir, "crashes.tsv")

    @Synchronized fun events(ctx: Context): List<CrashStats.Event> = try {
        statsFile(ctx).readLines().mapNotNull { CrashStats.decode(it) }
    } catch (e: Exception) { emptyList() }

    private fun addEvent(ctx: Context, pkg: String) {
        val now = System.currentTimeMillis()
        val version = try {
            ctx.packageManager.getPackageInfo(pkg.substringBefore(':'), 0).versionName.orEmpty()
        } catch (e: Exception) { "" }
        // بنحتفظ بـ 30 يوم وبحد أقصى 2000 كراش
        val keep = (events(ctx).filter { now - it.at < 30 * 86_400_000L } + CrashStats.Event(now, pkg, version)).takeLast(2000)
        try { statsFile(ctx).writeText(keep.joinToString("\n") { it.encode() }) } catch (e: Exception) { }
    }

    fun todayCount(ctx: Context): Int {
        val s = sp(ctx)
        return DayCount(s.getString("day", "").orEmpty(), s.getInt("count", 0)).on(today())
    }

    fun last(ctx: Context): Finding? = try {
        sp(ctx).getString("last", null)?.let { History.findingsFromJson(JSONArray(it)).firstOrNull() }
    } catch (e: Exception) { null }

    fun lastAt(ctx: Context): Long = sp(ctx).getLong("lastAt", 0L)

    // ---------------- شارة "مراقبة" ----------------
    /** عدد الكراشات (غير المكتومة) اللي حصلت من آخر مرة المستخدم فتح تبويب المراقبة. */
    fun unseen(ctx: Context): Int = sp(ctx).getInt("unseen", 0)

    fun markSeen(ctx: Context) {
        if (unseen(ctx) == 0) return
        sp(ctx).edit().putInt("unseen", 0).apply()
        poke()
    }
}

/** نص شارات التبويبات. كود صافي وبيتختبر. null = مفيش شارة، "" = نقطة بس. */
object TabBadges {
    /** كراش جديد ما اتشافش = رقم (لحد 9+)، غير كده نقطة لو المراقبة شغالة. */
    fun monitor(unseen: Int, watching: Boolean): String? = when {
        unseen > 9 -> "9+"
        unseen > 0 -> unseen.toString()
        watching -> ""
        else -> null
    }
}
