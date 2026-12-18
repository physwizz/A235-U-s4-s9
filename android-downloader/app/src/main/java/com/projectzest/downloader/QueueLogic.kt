package com.projectzest.downloader

/** الطابور وقيود التحميل (بطارية، مساحة، مدة، حصة). */

/** التحميلات اللي اتقطعت لما التطبيق اتقفل بتتعلّم بالنص ده، وبتكمّل لوحدها لما التطبيق يفتح. */
object ResumeLogic {
    const val MARK = "interrupted"
    fun shouldResume(status: Status, error: String?): Boolean = status == Status.FAILED && error == MARK
}

object ProgressLogic {
    private val SPEED = Regex("""\bat\s+(\d+(?:\.\d+)?)\s*([KMGT]?i?B/s)""", RegexOption.IGNORE_CASE)

    private val ARIA_SPEED = Regex("""\bDL:(\d+(?:\.\d+)?[KMG]?i?B)""")

    /** بيطلّع السرعة من سطر yt-dlp: "[download]  45.3% of 10.00MiB at 2.31MiB/s ETA 00:03" → "2.31MiB/s". null لو مش موجودة. */
    fun speed(line: String?): String? {
        val text = line ?: return null
        SPEED.find(text)?.let { return it.groupValues[1] + it.groupValues[2] }
        // سطر aria2c: "[#2089b0 400KiB/33MiB(1%) CN:4 DL:115KiB ETA:4m]"
        return ARIA_SPEED.find(text)?.let { it.groupValues[1] + "/s" }
    }
}

object ChargeLogic {
    /** BatteryManager.EXTRA_PLUGGED: 0 = على البطارية، أي قيمة تانية (AC/USB/لاسلكي) = موصول. */
    fun isPlugged(pluggedExtra: Int): Boolean = pluggedExtra != 0
}

/** عدد الأجزاء اللي yt-dlp بينزّلها مع بعض (-N). أكتر = أسرع غالبًا على النت السريع، وأقل = أهدى على الجهاز والنت الضعيف. */
object FragmentLogic {
    val STEPS = listOf(1, 4, 8, 16)
    const val DEFAULT = 4
    fun clamp(n: Int): Int = if (n in STEPS) n else DEFAULT
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
}

/** مجموع مدد العناصر المختارة (اللي مدتها مجهولة أو صفر بتتخطّى). */
object DurationLogic {
    fun total(durations: List<Int>): Int = durations.filter { it > 0 }.sum()
}

/** عدد التحميلات اللي بتشتغل مع بعض: 1 لـ 5 (الضغط بيلف). الباقي بيستنى في الطابور ويبدأ أول ما مكان يفضى. */
object ParallelLogic {
    const val DEFAULT = 3
    const val MAX = 5
    fun next(cur: Int): Int = if (cur >= MAX || cur < 1) 1 else cur + 1
    fun clamp(n: Int): Int = n.coerceIn(1, MAX)
}

/** نافذة تحميل زمنية: التحميلات الجديدة بتستنى لحد ما الساعة تدخل النافذة (مثلًا بالليل). بتتحقق وقت البداية بس، فاللي شغّال بيكمّل. */
enum class DlWindow(val start: Int, val end: Int) {
    OFF(0, 0), NIGHT(0, 6), LATE(23, 7);

    fun next(): DlWindow = values()[(ordinal + 1) % values().size]

    /** الساعة (0–23) جوّا النافذة؟ بتدعم النافذة اللي بتعدّي نص الليل (23 → 7). OFF = دايمًا مسموح. */
    fun allows(hour: Int): Boolean {
        val h = hour.coerceIn(0, 23)
        return when {
            this == OFF -> true
            start < end -> h in start until end
            else -> h >= start || h < end
        }
    }

    fun label(): String = String.format(java.util.Locale.US, "%02d:00–%02d:00", start, end)

    companion object { fun fromPref(s: String?): DlWindow = values().firstOrNull { it.name == s } ?: OFF }
}

/** تنضيف السجل تلقائيًا: بيشيل الخلصان/الفاشل/الملغي الأقدم من عدد أيام (الملفات نفسها مبتتمسحش). */
object RetentionLogic {
    /** 0 = مقفول. */
    val STEPS = listOf(0, 7, 30, 90)
    fun clamp(days: Int): Int = if (days in STEPS) days else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    /** الشغّال والمتوقّف بيتسابوا. createdAt = 0 (سجل قديم من غير تاريخ) بيتسيب برضه. */
    fun prune(items: List<DownloadItem>, days: Int, now: Long): List<DownloadItem> {
        if (days <= 0) return items
        val cutoff = now - days * 86_400_000L
        return items.filterNot {
            !it.favorite && (it.status == Status.DONE || it.status == Status.FAILED || it.status == Status.CANCELED) && it.createdAt in 1L until cutoff
        }
    }
}

/** الوقت المتبقي لكل التحميلات الشغّالة: العدد + أطول وقت (آخر واحد هيخلص). null لو أقل من اتنين (الواحد ليه ETA بتاعه). */
data class QueueEta(val count: Int, val sec: Long)

object QueueEtaLogic {
    fun of(items: List<DownloadItem>): QueueEta? {
        val live = items.filter { it.status == Status.DOWNLOADING && it.etaSec > 0 }
        return if (live.size < 2) null else QueueEta(live.size, live.maxOf { it.etaSec })
    }
}

/** ترتيب المستنّيين في الطابور: "قدّمه" بيحطه الأول. */
object QueueLogic {
    fun promote(waiting: List<String>, id: String): List<String> =
        if (id !in waiting) waiting else listOf(id) + waiting.filterNot { it == id }
}

// ====================== إضافات v11 ======================

/** حد أقصى لحجم الملف (--max-filesize). null = من غير حد. yt-dlp بيتخطّى الملف الأكبر من غير ما يرمي خطأ، فالمحرّك بيحوّل غياب الملف لرسالة بنعرف نتعرّف عليها (MESSAGE). */
object SizeLimitLogic {
    val STEPS: List<String?> = listOf(null, "100M", "500M", "1G")
    const val MESSAGE = "larger than size limit"
    fun clamp(v: String?): String? = if (v in STEPS) v else null
    fun next(cur: String?): String? = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
}

/** أقل مساحة فاضية (بالـ MB) قبل ما التحميل يتمنع. الافتراضي 300. */
object SpaceLogic {
    val STEPS = listOf(300, 1024, 2048)
    const val DEFAULT = 300
    fun clamp(mb: Int): Int = if (mb in STEPS) mb else DEFAULT
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
    fun bytes(mb: Int): Long = clamp(mb) * 1024L * 1024L
    fun label(mb: Int): String = clamp(mb).let { if (it >= 1024) "${it / 1024}GB" else "${it}MB" }
}

/** حماية البطارية: التحميلات الجديدة بتستنى لو البطارية أقل من نسبة معيّنة وغير موصول بشاحن. 0 = مقفول. */
object BatteryGuardLogic {
    val STEPS = listOf(0, 15, 30)
    fun clamp(p: Int): Int = if (p in STEPS) p else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    /** percent < 0 = مجهولة (منمنعش). */
    fun shouldHold(percent: Int, plugged: Boolean, minPercent: Int): Boolean =
        clamp(minPercent) > 0 && !plugged && percent in 0 until clamp(minPercent)
}

/** "احتفظ بآخر N" في الاشتراك. 0 = مقفول. المفضّل مبيتحسبش ومبيتمسحش. */
object KeepLastLogic {
    val STEPS = listOf(0, 3, 5, 10)
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(cur) + 1) % STEPS.size]

    fun toRemove(items: List<DownloadItem>, subId: String, keep: Int): List<DownloadItem> =
        if (keep <= 0) emptyList()
        else items.filter { it.subId == subId && it.status == Status.DONE && !it.favorite }
            .sortedByDescending { it.createdAt }.drop(keep)
}

// ====================== إضافات v18 ======================

/** مواعيد الفحص لكل اشتراك. 0 = زي الإعداد العام. */
object SubDueLogic {
    val STEPS = listOf(0, 6, 12, 24, 72, 168)
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(cur) + 1) % STEPS.size]
    fun hours(own: Int, global: Int): Int = if (own > 0) own else global

    /** نص ساعة سماحية لأن WorkManager مبيصحاش بالدقيقة. */
    fun due(lastCheck: Long, now: Long, hours: Int): Boolean =
        lastCheck <= 0 || now - lastCheck >= hours * 3_600_000L - 1_800_000L
}

object AutoBackupLogic {
    const val EVERY_MS = 7 * 86_400_000L
    fun due(last: Long, now: Long): Boolean = now - last >= EVERY_MS || now < last
}

// ====================== إضافات v20 ======================

/** تنضيف الملفات نفسها (مش السجل بس): الخلصان الأقدم من N يوم. المثبّت (favorite) مبيتلمسش أبدًا. */
object FileCleanLogic {
    /** 0 = مقفول. */
    val STEPS = listOf(0, 30, 60, 90)
    fun clamp(days: Int): Int = if (days in STEPS) days else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    fun candidates(items: List<DownloadItem>, days: Int, now: Long): List<DownloadItem> {
        if (days <= 0) return emptyList()
        val cutoff = now - days * 86_400_000L
        return items.filter { it.status == Status.DONE && !it.favorite && it.savedUri != null && it.createdAt in 1L until cutoff }
    }

    fun totalBytes(list: List<DownloadItem>): Long = list.sumOf { it.sizeBytes }
}

/** حد أقصى لحجم اللي نزّلته (من السجل). لما يتعدّى التحميلات الجديدة بتفشل برسالة واضحة. 0 = من غير حد. */
object QuotaLogic {
    val STEPS = listOf(0, 5, 10, 20)
    fun clamp(gb: Int): Int = if (gb in STEPS) gb else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
    fun used(items: List<DownloadItem>): Long = items.filter { it.status == Status.DONE }.sumOf { it.sizeBytes }
    fun exceeded(usedBytes: Long, gb: Int): Boolean = clamp(gb) > 0 && usedBytes >= clamp(gb) * 1024L * 1024L * 1024L
}

/** ساعات هدوء: إشعار "التحميل خلص" (للملف أو الملخّص) مبيظهرش جوّا النافذة. نفس نوافذ التحميل الليلية، OFF = مقفول. */
object QuietLogic {
    fun suppress(window: DlWindow, hour: Int): Boolean = window != DlWindow.OFF && window.allows(hour)
}

/** نشاط آخر 7 أيام: عدد التحميلات الخلصانة في كل يوم (آخر عنصر = النهاردة). offsetMs = فرق التوقيت المحلي عن UTC. */
object WeeklyLogic {
    fun lastSevenDays(items: List<DownloadItem>, now: Long, offsetMs: Long): List<Int> {
        val day = 86_400_000L
        val today = Math.floorDiv(now + offsetMs, day)
        val out = IntArray(7)
        items.filter { it.status == Status.DONE && it.createdAt > 0L }.forEach {
            val ago = today - Math.floorDiv(it.createdAt + offsetMs, day)
            if (ago in 0L..6L) out[6 - ago.toInt()]++
        }
        return out.toList()
    }
}

/** سقف جودة "توفير باقة" (بالارتفاع). */
object DataCapLogic {
    val STEPS = listOf(360, 480, 720)
    const val DEFAULT = 480
    fun clamp(h: Int): Int = if (h in STEPS) h else DEFAULT
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
}

/** فاصل بين بداية كل تحميلة والتانية (ثواني). بيخفّف طلبات 429 في القوايم الكبيرة. 0 = مقفول. */
object StartGapLogic {
    val STEPS = listOf(0, 5, 15, 30)
    fun clamp(s: Int): Int = if (s in STEPS) s else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    /** أقصى عدد تحميلات ممكن تبقى محجوزة ورا بعض (حد التحميلات المتزامنة 4)، فالانتظار مبيعدّيش كده × الفاصل. */
    const val MAX_QUEUED = 4

    /**
     * كام ملّي ثانية لازم تستنى تحميلة بتبدأ دلوقتي. lastStartMs = وقت بداية آخر تحميلة محجوزة (0 = مفيش).
     * بيرجّع مدة مش سالبة، ومحدودة عشان لو الساعة رجعت لورا التحميل ميستناش ساعات.
     */
    fun waitMs(lastStartMs: Long, nowMs: Long, gapSec: Int): Long {
        val gap = clamp(gapSec) * 1000L
        if (gap == 0L || lastStartMs <= 0L) return 0L
        return (lastStartMs + gap - nowMs).coerceIn(0L, gap * MAX_QUEUED)
    }
}

/**
 * حد أقصى لمدة التحميل الفردي بالدقايق. 0 = من غير حد. المدة المجهولة (بث مباشر مثلًا) بتعدّي.
 * لو المدة معروفة قبل التحميل بنرفض من غير ما نفتح النت، ولو مجهولة yt-dlp بيفلتر بـ --match-filter.
 */
object DurationCapLogic {
    val STEPS = listOf(0, 30, 60, 120)
    const val MESSAGE = "longer than duration limit"
    fun clamp(m: Int): Int = if (m in STEPS) m else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    fun exceeds(durationSec: Int, maxMin: Int): Boolean = clamp(maxMin) > 0 && durationSec > clamp(maxMin) * 60

    /** "<=?" معناها: لو المدة مش موجودة العنصر يعدّي. */
    fun args(maxMin: Int, local: Boolean): List<List<String>> =
        if (clamp(maxMin) == 0 || local) emptyList() else listOf(listOf("--match-filter", "duration<=?${clamp(maxMin) * 60}"))

    /** الفلتر بيخلّي yt-dlp يتخطّى من غير خطأ، فالمحرّك بيحوّل غياب الملف لرسالة نعرف نتعرّف عليها. */
    fun isCapError(message: String?): Boolean =
        message?.contains(MESSAGE, ignoreCase = true) == true || message?.contains(MinDurationLogic.MESSAGE, ignoreCase = true) == true ||
            message?.contains(MinDurationLogic.LIVE_MESSAGE, ignoreCase = true) == true
}

/**
 * حد أدنى لمدة التحميل بالثواني (تخطّي Shorts والمقاطع القصيرة). 0 = من غير حد. المدة المجهولة بتعدّي.
 * yt-dlp بيعتبر كل `--match-filter` بديل للتاني (OR)، فالحدّين الأدنى والأقصى لازم يتدمجوا في فلتر واحد بـ `&`،
 * عشان كده المحرّك بيستخدم [filterArgs] بدل DurationCapLogic.args لما الحدّين يتفعّلوا.
 */
object MinDurationLogic {
    val STEPS = listOf(0, 30, 60, 180)
    const val MESSAGE = "shorter than minimum duration"
    fun clamp(s: Int): Int = if (s in STEPS) s else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    /** مدة معروفة وأقصر من الحد؟ (0 = مجهولة، بتعدّي.) */
    fun tooShort(durationSec: Int, minSec: Int): Boolean = clamp(minSec) > 0 && durationSec in 1 until clamp(minSec)

    /** فلتر واحد بيجمع الحد الأدنى والأقصى (كل واحد بيعدّي لو المدة مش موجودة). */
    fun filterArgs(minSec: Int, maxMin: Int, local: Boolean, skipLive: Boolean = false): List<List<String>> {
        if (local) return emptyList()
        val parts = mutableListOf<String>()
        if (skipLive) parts += "!is_live"
        if (clamp(minSec) > 0) parts += "duration>=?${clamp(minSec)}"
        if (DurationCapLogic.clamp(maxMin) > 0) parts += "duration<=?${DurationCapLogic.clamp(maxMin) * 60}"
        return if (parts.isEmpty()) emptyList() else listOf(listOf("--match-filter", parts.joinToString("&")))
    }

    /** رسالة الفشل لما yt-dlp يتخطّى من غير خطأ والمدة كانت مجهولة قبل التحميل. */
    fun skippedMessage(minSec: Int, maxMin: Int, skipLive: Boolean = false): String {
        val short = if (clamp(minSec) > 0) "Video is $MESSAGE (${clamp(minSec)}s)" else null
        val long = if (DurationCapLogic.clamp(maxMin) > 0) "Video is ${DurationCapLogic.MESSAGE} (${DurationCapLogic.clamp(maxMin)} min)" else null
        val base = when {
            short != null && long != null -> "Video is ${DurationCapLogic.MESSAGE} (${DurationCapLogic.clamp(maxMin)} min) or $MESSAGE (${clamp(minSec)}s)"
            short != null -> short
            else -> long
        }
        return when {
            base == null -> if (skipLive) "Video is a $LIVE_MESSAGE" else "output file not found"
            skipLive -> "$base or $LIVE_MESSAGE"
            else -> base
        }
    }

    const val LIVE_MESSAGE = "live stream (skipped by setting)"
}

/** لو وضع توفير الطاقة في النظام شغّال والخيار مفعّل، التحميلات الجديدة بتستنى. */
object PowerSaveLogic {
    fun shouldHold(enabled: Boolean, powerSave: Boolean): Boolean = enabled && powerSave
}

/** حد أقصى لعدد العناصر المنتهية في السجل (الأحدث بيفضل). الشغّال والمتوقّف والمثبّت بيتسابوا. */
object HistoryCapLogic {
    val STEPS = listOf(0, 100, 300, 1000)
    fun clamp(n: Int): Int = if (n in STEPS) n else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    private fun prunable(i: DownloadItem) = !i.favorite && (i.status == Status.DONE || i.status == Status.FAILED || i.status == Status.CANCELED)

    /** بيحافظ على ترتيب القايمة الأصلي. */
    fun prune(items: List<DownloadItem>, max: Int): List<DownloadItem> {
        val cap = clamp(max)
        if (cap == 0) return items
        val finished = items.filter { prunable(it) }
        if (finished.size <= cap) return items
        val keep = finished.sortedByDescending { it.createdAt }.take(cap).map { it.id }.toSet()
        return items.filter { !prunable(it) || it.id in keep }
    }
}
