package com.projectzest.log

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ApplicationExitInfo (أندرويد 11+): ليه عملية التطبيق ده اتقتلت، حتى لو مفيش أي كراش في اللوج
 * (LMK، OOM، إيقاف من النظام، ANR...). بيشتغل لتطبيق Zest Log نفسه بس (قيد من النظام) ومش محتاج READ_LOGS.
 * بالروت (readRoot) بنجيب كل التطبيقات من dumpsys activity exit-info.
 */
object ExitInfo {
    private class Meta(val name: String, val sev: Int, val why: String, val fix: String)

    private fun meta(reason: Int): Meta? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> Meta("ANR", SEV_HANG,
            tr("التطبيق ماردش في الوقت المسموح فالنظام قتله.", "The app didn't respond in the allowed time, so the system killed it."), tr("افتح trace الـ ANR (لو متاح) وانقل الشغل التقيل من الـ Main thread.", "Open the ANR trace (if available) and move heavy work off the Main thread."))
        ApplicationExitInfo.REASON_CRASH -> Meta(tr("كراش Java/Kotlin", "Java/Kotlin crash"), SEV_CRASH,
            tr("استثناء ما اتمسكش في التطبيق.", "An uncaught exception in the app."), tr("شوف الـ stack trace في logcat وقت الكراش أو في DropBox.", "Check the stack trace in logcat at crash time or in DropBox."))
        ApplicationExitInfo.REASON_CRASH_NATIVE -> Meta(tr("كراش Native", "Native crash"), SEV_CRASH,
            tr("crash في كود C/C++ (signal).", "A crash in C/C++ code (signal)."), tr("فك الرموز بملف .so فيه symbols وشوف الـ tombstone.", "Symbolize with a .so file that has symbols and check the tombstone."))
        ApplicationExitInfo.REASON_LOW_MEMORY -> Meta(tr("قتل بسبب قلة الذاكرة (LMK)", "Killed due to low memory (LMK)"), SEV_SYSTEM,
            tr("النظام قتل العملية عشان الجهاز كان ناقص رامات، مش غلط في الكود بالضرورة.", "The system killed the process because the device was low on RAM, not necessarily a bug in the code."),
            tr("قلّل استهلاك الذاكرة (صور كبيرة، caches)، وطبّق onTrimMemory، وشوف الـ pss/rss في الـ trace.", "Reduce memory use (large images, caches), implement onTrimMemory, and check pss/rss in the trace."))
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> Meta(tr("استهلاك زيادة للموارد", "Excessive resource usage"), SEV_SYSTEM,
            tr("النظام قتل التطبيق لاستهلاكه الزايد (CPU/بطارية/ذاكرة).", "The system killed the app for excessive usage (CPU/battery/memory)."), tr("راجع الشغل الخلفي والـ wakelocks وسجل الـ CPU.", "Review background work, wakelocks, and the CPU log."))
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> Meta(tr("فشل بدء العملية", "Process failed to start"), SEV_CRASH,
            tr("العملية وقعت وهي بتبدأ (Application.onCreate أو ContentProvider أو تحميل مكتبة).", "The process crashed while starting (Application.onCreate, a ContentProvider, or loading a library)."),
            tr("افحص Application.onCreate والـ providers وتحميل المكتبات الأصلية (UnsatisfiedLinkError).", "Check Application.onCreate, the providers, and native library loading (UnsatisfiedLinkError)."))
        ApplicationExitInfo.REASON_SIGNALED -> Meta(tr("اتقتل بـ signal", "Killed by a signal"), SEV_SYSTEM,
            tr("وصلها signal (غالباً SIGKILL) من النظام أو أداة خارجية.", "It received a signal (usually SIGKILL) from the system or an external tool."), tr("شوف الـ status (رقم الـ signal) والـ description.", "Look at the status (signal number) and the description."))
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> Meta(tr("تغيّر صلاحية", "Permission changed"), SEV_SYSTEM,
            tr("المستخدم غيّر صلاحية فالنظام أعاد تشغيل العملية.", "The user changed a permission so the system restarted the process."), tr("ده طبيعي؛ اتأكد إن التطبيق بيكمّل بسلاسة بعد إعادة التشغيل.", "This is normal; make sure the app resumes smoothly after the restart."))
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> Meta(tr("اعتمادية ماتت", "Dependency died"), SEV_SYSTEM,
            tr("عملية أو provider معتمد عليه التطبيق وقع.", "A process or provider the app depends on crashed."), tr("شوف مين الـ provider/service اللي وقع.", "Check which provider/service crashed."))
        ApplicationExitInfo.REASON_OTHER -> Meta(tr("سبب تاني", "Other reason"), SEV_SYSTEM, tr("النظام ماحددش سبب معيّن.", "The system gave no specific reason."), tr("اقرأ الـ description.", "Read the description."))
        else -> if (Build.VERSION.SDK_INT >= 31 && reason == ApplicationExitInfo.REASON_FREEZER)
            Meta(tr("جُمّدت العملية (freezer)", "Process frozen (freezer)"), SEV_SYSTEM, tr("النظام جمّد العملية الخلفية ثم قتلها.", "The system froze the background process and then killed it."), tr("قلّل الشغل الخلفي.", "Reduce background work."))
        else null   // EXIT_SELF / USER_REQUESTED / USER_STOPPED / UNKNOWN: مش مشكلة
    }

    fun read(ctx: Context): List<Finding> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        return try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
            val out = ArrayList<Finding>()
            val infos = am.getHistoricalProcessExitReasons(null, 0, 0)
            infos.forEachIndexed { i, e ->
                val m = meta(e.reason) ?: return@forEachIndexed
                val trace = try {
                    e.traceInputStream?.let { Io.readText(it, 200_000).text }.orEmpty()
                } catch (ex: Exception) { "" }
                val details = buildString {
                    append("process: ${e.processName}, importance: ${e.importance}, status: ${e.status}")
                    if (e.pss > 0) append(", pss: ${e.pss}KB")
                    if (e.rss > 0) append(", rss: ${e.rss}KB")
                    if (!e.description.isNullOrBlank()) append("\n${e.description}")
                }
                out += Finding(
                    tr("سبب إنهاء العملية", "Process exit reason"), m.name, details, m.why, m.fix, null, trace,
                    severity = m.sev, pkg = e.processName.substringBefore(':'), index = i,
                    time = fmt.format(Date(e.timestamp)),
                )
            }
            out
        } catch (e: Exception) { emptyList() }
    }

    // ---- بالروت: كل التطبيقات من dumpsys activity exit-info ----
    private val recRe = Regex("""ApplicationExitInfo #\d+:""")
    private val tsRe = Regex("""timestamp=(\d{4}-(\d\d-\d\d \d\d:\d\d:\d\d))""")
    private val procRe = Regex("""process=(\S+)""")
    private val reasonRe = Regex("""\breason=(\d+)""")
    private val statusRe = Regex("""\bstatus=(-?\d+)""")
    private val impRe = Regex("""\bimportance=(\d+)""")
    private val pssRe = Regex("""\bpss=(\S+)""")
    private val rssRe = Regex("""\brss=(\S+)""")
    private val descRe = Regex("""\bdescription=(.*?)(?:\s+state=|\s+trace=|$)""", RegexOption.MULTILINE)

    /** محتاج root. بيرجّع أسباب الإنهاء لكل التطبيقات (الأحدث الأول، أقصى max). */
    fun readRoot(max: Int = 200): List<Finding> =
        Root.run("dumpsys activity exit-info", 3_000_000, 30_000)?.let { parseDumpsys(it, max) }.orEmpty()

    /** بيحلل خرج dumpsys activity exit-info (الصيغة بتختلف شوية بين الإصدارات، فالـ regex متساهل). */
    fun parseDumpsys(text: String, max: Int = 200): List<Finding> {
        val out = ArrayList<Pair<String, Finding>>()
        val blocks = recRe.split(text).drop(1)
        for (b in blocks) {
            val rec = b.lineSequence().takeWhile { !it.contains("package:") && !it.contains("Historical Process Exit") }
                .joinToString("\n").trim()
            val reason = reasonRe.find(rec)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val m = meta(reason) ?: continue
            val proc = procRe.find(rec)?.groupValues?.get(1).orEmpty()
            val ts = tsRe.find(rec)
            val desc = descRe.find(rec)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() && it != "null" }
            val details = buildString {
                append("process: $proc")
                impRe.find(rec)?.let { append(", importance: ${it.groupValues[1]}") }
                statusRe.find(rec)?.let { append(", status: ${it.groupValues[1]}") }
                pssRe.find(rec)?.groupValues?.get(1)?.takeIf { it != "0" }?.let { append(", pss: $it") }
                rssRe.find(rec)?.groupValues?.get(1)?.takeIf { it != "0" }?.let { append(", rss: $it") }
                if (desc != null) append("\n$desc")
            }
            out += (ts?.groupValues?.get(1).orEmpty()) to Finding(
                tr("سبب إنهاء العملية", "Process exit reason"), m.name, details, m.why, m.fix, null, rec,
                severity = m.sev, pkg = proc.substringBefore(':'),
                time = ts?.groupValues?.get(2).orEmpty(),
            )
        }
        return out.sortedByDescending { it.first }.take(max).mapIndexed { i, (_, f) -> f.copy(index = i) }
    }
}
