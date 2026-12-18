package com.projectzest.log

/** تنسيق نصوص بسيط (عربي: أرقام هندية + جمع الوحدات + "من ٣ ساعات"، وإنجليزي: "3 hours ago"). منطق صافي بدون أندرويد عشان يتختبر. */
object ArText {
    private const val ARABIC_DIGITS = "٠١٢٣٤٥٦٧٨٩"

    /** عربي: 5 → "٥"، 12 → "١٢". إنجليزي: الأرقام العادية. */
    fun digits(n: Int): String =
        if (!Lang.ar) n.toString()
        else n.toString().map { c -> if (c in '0'..'9') ARABIC_DIGITS[c - '0'] else c }.joinToString("")

    /**
     * عدد + وحدة بالمصري: 1 → "ساعة"، 2 → "ساعتين"، 3..10 → "٣ ساعات"، 11+ → "١١ ساعة".
     * [one] المفرد، [two] المثنى، [few] جمع 3..10، [many] تمييز 11 فما فوق.
     * بالإنجليزي: 1 → [one] زي ما هي، وغير كده "n [few]" (مثلاً "3 hours").
     */
    fun unit(n: Int, one: String, two: String, few: String, many: String): String {
        if (!Lang.ar) return if (n == 1) "1 $one" else "$n $few"
        return when {
            n == 1 -> one
            n == 2 -> two
            n in 3..10 -> "${digits(n)} $few"
            else -> "${digits(n)} $many"
        }
    }

    /** "من ٣ ساعات" / "من يومين" / "من لحظات" (إنجليزي: "3 hours ago"). [now] و[at] بالمللي ثانية. صفر أو سالب (لسه ما حصلش) = "". */
    fun ago(at: Long, now: Long): String {
        if (at <= 0L) return ""
        val s = ((now - at) / 1000).coerceAtLeast(0)
        if (!Lang.ar) return when {
            s < 60 -> "moments ago"
            s < 3600 -> unit((s / 60).toInt(), "minute", "minutes", "minutes", "minutes") + " ago"
            s < 86_400 -> unit((s / 3600).toInt(), "hour", "hours", "hours", "hours") + " ago"
            else -> unit((s / 86_400).toInt(), "day", "days", "days", "days") + " ago"
        }
        return when {
            s < 60 -> "من لحظات"
            s < 3600 -> "من " + unit((s / 60).toInt(), "دقيقة", "دقيقتين", "دقايق", "دقيقة")
            s < 86_400 -> "من " + unit((s / 3600).toInt(), "ساعة", "ساعتين", "ساعات", "ساعة")
            else -> "من " + unit((s / 86_400).toInt(), "يوم", "يومين", "أيام", "يوم")
        }
    }
}

/** حالة تبويب المراقبة: (شغّال؟ ، نص) لكل سطر، وجملة واحدة منهم كلهم. */
object MonitorStatus {
    class Line(val on: Boolean, val text: String)

    fun lines(watching: Boolean, recording: Boolean, live: Boolean, lastCrashAt: Long, now: Long): List<Line> = buildList {
        add(Line(watching, if (watching) tr("المراقبة شغالة", "Monitoring is on") else tr("المراقبة واقفة", "Monitoring is off")))
        add(Line(recording, if (recording) tr("التسجيل شغال", "Recording is on") else tr("التسجيل واقف", "Recording is off")))
        if (live) add(Line(true, tr("اللوج الحي شغال", "Live log is on")))
        val ago = ArText.ago(lastCrashAt, now)
        add(Line(ago.isNotEmpty(), if (ago.isEmpty()) tr("مفيش كراش اتسجّل لسه", "No crash recorded yet") else tr("آخر كراش $ago", "Last crash $ago")))
    }

    /** "المراقبة شغالة، التسجيل شغال، آخر كراش من ٣ ساعات". */
    fun sentence(watching: Boolean, recording: Boolean, live: Boolean, lastCrashAt: Long, now: Long): String =
        lines(watching, recording, live, lastCrashAt, now).joinToString(tr("، ", ", ")) { it.text }
}

/** شرح قصير للمصطلحات التقنية، بيظهر لما المستخدم يدوس على "؟" جنب الكلمة. */
object Glossary {
    private val terms: Map<String, String> get() = linkedMapOf(
        "mapping" to tr("ملف بيرجّع أسماء الدوال المخبّية لأسمائها الحقيقية، فتقدر تفهم الكراش. (تقني: mapping.txt من R8/ProGuard.)", "A file that turns scrambled names back into the real ones, so you can understand the crash. (Technical: mapping.txt from R8/ProGuard.)"),
        "symbols" to tr("ملفات بتخلّي كراش الأجزاء العميقة من التطبيق يظهر بأسماء مفهومة مش أرقام. (تقني: ملفات .so فيها symbols للكود native.)", "Files that make crashes in the app's low-level parts show readable names instead of numbers. (Technical: .so files with symbols for native code.)"),
        "dropbox" to tr("سجل جوه الموبايل بيحتفظ بالكراشات القديمة حتى لو التطبيق ما كانش بيسجّل وقتها. (تقني: DropBox في أندرويد.)", "A log inside the phone that keeps old crashes even if the app wasn't recording at the time. (Technical: Android DropBox.)"),
        "exitinfo" to tr("بيقولك ليه أندرويد قفل التطبيق آخر مرة: كراش، تعليق، ذاكرة قليلة، أو إنت شلته. (تقني: ExitInfo.)", "Tells you why Android last closed the app: a crash, a freeze, low memory, or you removed it. (Technical: ExitInfo.)"),
        "tombstones" to tr("ملفات بيسيبها النظام لما جزء عميق من تطبيق يقع، وفيها تفاصيل تفيد المطوّر. (تقني: tombstones بتتكتب مع SIGSEGV وفيها الـ stack والـ registers.)", "Files the system leaves when a deep part of an app crashes, with details useful to a developer. (Technical: tombstones written on SIGSEGV, with stack and registers.)"),
        "pstore" to tr("ذاكرة بتفضل محفوظة لو الموبايل عمل ريستارت فجأة، فيها اللي حصل قبل ما يقع. (تقني: pstore بيحفظ لوج الكيرنل قبل الـ kernel panic.)", "Memory that stays saved if the phone restarts suddenly, holding what happened just before. (Technical: pstore keeps the kernel log before a kernel panic.)"),
        "bugreport" to tr("لقطة كاملة لحالة الموبايل في اللحظة دي. تقيلة وبتاخد من دقيقة لـ 3. (تقني: bugreport فيه لوج وذاكرة وبطارية وtraces.)", "A full snapshot of the phone's state right now. It's heavy and takes 1-3 minutes. (Technical: bugreport with log, memory, battery and traces.)"),
        "bootlogger" to tr("بيسجّل اللي بيحصل وقت تشغيل الموبايل، عشان لو فيه مشكلة في الإقلاع تلاقيها بعد الريستارت. من غيره التسجيل ده بيضيع.", "Records what happens while the phone starts up, so a boot problem can still be found after the restart. Without it that record is lost."),
        "record" to tr("بيسجّل اللي بيحصل في الموبايل باستمرار في ملفات، فتقدر تشوف اللي حصل قبل الكراش. (تقني: ملفات دوّارة بتتمسح القديمة منها.)", "Keeps recording what happens on the phone into files, so you can see what led to a crash. (Technical: rotating files, oldest ones get deleted.)"),
        "live" to tr("بيعرض اللي بيحصل في الموبايل لحظة بلحظة، وأي كراش جديد بيظهر لوحده في التحليل. (تقني: logcat مباشر.)", "Shows what's happening on the phone moment by moment, and any new crash appears in the analysis by itself. (Technical: live logcat.)"),
        "readlogs" to tr("إذن خاص بيخلّي Zest Log يشوف مشاكل باقي التطبيقات. بتديه مرة واحدة بس، بأمر من الكمبيوتر أو لو الموبايل متروّت. (تقني: READ_LOGS عن طريق أمر adb أو root.)", "A special permission that lets Zest Log see other apps' problems. You grant it once, from a computer or if the phone is rooted. (Technical: READ_LOGS via an adb command or root.)"),
        "root" to tr("لو الموبايل متروّت، التطبيق يقدر يشوف كل المشاكل من غير أمر من الكمبيوتر. (تقني: بيقرا اللوج وANR والكيرنل وtombstones.)", "If the phone is rooted, the app can see every problem without a command from a computer. (Technical: reads the log, ANR, kernel and tombstones.)"),
    )

    fun explain(key: String): String? = terms[key.lowercase()]
    fun keys(): Set<String> = terms.keys
}
