package com.projectzest.downloader

import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

/** قراءة قوايم التشغيل على دفعات: أول دفعة صغيرة تظهر فورًا، والباقي بيتكمّل في الخلفية. */
object PlaylistBatchLogic {
    /** حجم الدفعة الأولى (--playlist-end). صفحة يوتيوب الأولى فيها 100، فـ 40 بيخلّص بعد أول صفحة. */
    const val FIRST = 40

    /** لو الدفعة الأولى رجعت أقل من المطلوب يبقى القايمة كلها اتقرت ومفيش داعي لطلب تاني. */
    fun needsMore(firstCount: Int, requested: Int = FIRST, max: Int = PlaylistLogic.MAX): Boolean =
        firstCount >= requested && requested < max

    /**
     * الاختيار بعد وصول القايمة الكاملة: اللي كان مختاره المستخدم من العناصر الأولى بيفضل زي ما هو،
     * والعناصر الجديدة بتاخد الاختيار الافتراضي ([defaultPick]) زي أي قايمة جديدة.
     */
    fun mergePicked(shown: List<String>, full: List<String>, picked: Set<String>, defaultPick: (String) -> Boolean): Set<String> {
        val known = shown.toHashSet()
        val inFull = full.toHashSet()
        return picked.filterTo(LinkedHashSet()) { it in inFull } + full.filter { it !in known && defaultPick(it) }
    }
}

/** غلاف الـ MP3: ننزّله مرة بصيغة jpg ونحطه بنفسنا بدل ما yt-dlp يحوّله بـ FFmpeg مع كل ملف. */
object CoverPlanLogic {
    private val YT_ID = Regex("""/vi(?:_webp)?/([A-Za-z0-9_-]{11})/""")

    /**
     * yt-dlp هو اللي يدمج الغلاف (الطريقة القديمة)؟ لا لو المستخدم اختار غلاف بنفسه، ولا لو إحنا هنجيبه.
     * بنرجع للطريقة القديمة لو الميزة مقفولة، أو فيه بروكسي (اتصالنا المباشر مش هيعدّي منه)، أو مفيش رابط صورة.
     */
    fun ytDlpEmbeds(hasCustomCover: Boolean, fastCover: Boolean, hasProxy: Boolean, thumbnail: String?): Boolean =
        !hasCustomCover && !ownFetch(fastCover, hasProxy, thumbnail)

    fun ownFetch(fastCover: Boolean, hasProxy: Boolean, thumbnail: String?): Boolean =
        fastCover && !hasProxy && !thumbnail.isNullOrBlank() && thumbnail.startsWith("http")

    /** روابط الغلاف بالترتيب. يوتيوب: hq720 (16:9 من غير أشرطة سودا) وبعده mqdefault. غيره: الرابط نفسه. */
    fun candidates(thumbnail: String?): List<String> {
        val t = thumbnail?.takeIf { it.startsWith("http") } ?: return emptyList()
        val id = YT_ID.find(t)?.groupValues?.get(1)
        if (id != null && "ytimg.com" in t) {
            return listOf("https://i.ytimg.com/vi/$id/hq720.jpg", "https://i.ytimg.com/vi/$id/mqdefault.jpg")
        }
        return listOf(t)
    }

    /** MP3 (مش m4a/opus/flac)؟ الغلاف المدمج بيتحط للـ MP3 بس. */
    fun isMp3(kind: Kind, quality: String): Boolean = kind == Kind.AUDIO && quality != "m4a" && quality != "opus" && quality != "flac"

    /** ملف JPEG؟ (FF D8 FF). لو لأ بنحوّله بـ BitmapFactory. */
    fun isJpeg(b: ByteArray): Boolean = b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte()

    /** أصغر صورة نقبلها كغلاف (الصور الصغيرة جدًا غالبًا placeholder). */
    const val MIN_BYTES = 2_000
    const val MAX_BYTES = 4_000_000
}

/** العدد المتزامن التلقائي: بيقلّ لو الجهاز سخن أو البطارية قليلة، وبيزيد واحد لو السرعة واطية والجهاز مرتاح. */
object AdaptiveParallelLogic {
    data class Signals(
        val tempC: Float,          // حرارة البطارية (-1 = مجهولة)
        val batteryPct: Int,       // -1 = مجهول
        val charging: Boolean,
        val powerSave: Boolean,
        val running: Int,          // عدد التحميلات الشغّالة دلوقتي
        val waiting: Int,          // عدد المستنيين
        val avgSpeedBps: Float?,   // متوسط سرعة اللي بينزّل فعلًا (null = مجهول)
    )

    const val HOT_C = 42f
    const val VERY_HOT_C = 45f
    const val LOW_BATTERY = 20
    const val SLOW_BPS = 400_000f // أقل من حوالي 400KB/s لكل تحميلة = بطيء

    /** [base] اللي اختاره المستخدم (1..MAX). الناتج بين 1 و MAX ومبيعدّيش base + 1 أبدًا. */
    fun effective(base: Int, s: Signals): Int {
        val b = ParallelLogic.clamp(base)
        if (s.tempC >= VERY_HOT_C) return 1
        var n = b
        val hot = s.tempC >= HOT_C
        val lowBattery = s.batteryPct in 0 until LOW_BATTERY && !s.charging
        if (hot) n -= 1
        if (lowBattery) n -= 1
        if (s.powerSave) n -= 1
        if (n < b) return n.coerceAtLeast(1)
        // مفيش ضغط: نزوّد واحد بس لو فيه مستنيين وكل اللي شغّال بطيء (ومش على بطارية بتفضى)
        val slow = s.avgSpeedBps?.let { it in 0f..SLOW_BPS } == true
        val canRaise = s.running >= b && s.waiting > 0 && slow && (s.charging || s.batteryPct < 0 || s.batteryPct >= 50) && s.tempC < HOT_C - 4f
        return if (canRaise) (b + 1).coerceAtMost(ParallelLogic.MAX) else b
    }
}

/** تفصيل زمن التحليل لكل مرحلة (للتقرير). */
object StageLogic2 {
    private fun sec(ms: Long) = String.format(Locale.US, "%.1fs", ms / 1000.0)

    /** "engine 0.0s · extract 2.1s · sort 0.04s" */
    fun analysis(engineMs: Long, extractMs: Long, sortMs: Long, jsonBytes: Long = -1): String =
        "engine ${sec(engineMs)} · extract ${sec(extractMs)} · sort ${sec(sortMs)}" +
            (if (jsonBytes < 0) "" else " · json ${(jsonBytes + 512) / 1024}KB")

    /** أول بايت: من بداية التحميل لأول سطر تقدّم. */
    fun firstByte(ms: Long): String = "first byte ${sec(ms)}"

    const val FB_KEEP = 10

    /** آخر [FB_KEEP] قراءات أول-بايت كنص "1200,950,…". */
    fun pushFirstByte(csv: String?, ms: Long): String =
        (csv.orEmpty().split(',').mapNotNull { it.toLongOrNull() } + ms.coerceAtLeast(0)).takeLast(FB_KEEP).joinToString(",")

    /** "download first byte: avg 1.4s · last 0.9s (n=7)" أو فاضي. */
    fun firstByteSummary(csv: String?): String {
        val v = csv.orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        if (v.isEmpty()) return ""
        return "download first byte: avg ${sec(v.sum() / v.size)} · last ${sec(v.last())} (n=${v.size})"
    }
}

/** حارس كاش yt-dlp بعد نقله لـ filesDir: النظام مبقاش بيمسحه، فنقصّه بنفسنا لو كبر. */
object CacheGuard {
    const val MAX_BYTES = 64L * 1024 * 1024

    fun size(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** بيرجّع true لو مسح الكاش لأنه عدّى الحد. */
    fun trim(dir: File, maxBytes: Long = MAX_BYTES): Boolean {
        if (!dir.isDirectory || size(dir) <= maxBytes) return false
        dir.deleteRecursively()
        return true
    }

    /** نقل الكاش القديم (من cacheDir) لو الجديد لسه مش موجود، وإلا نمسح القديم. */
    fun migrate(old: File, new: File) {
        if (!old.exists()) return
        if (!new.exists() && old.renameTo(new)) return
        old.deleteRecursively()
    }
}

/** فحص حزمة yt-dlp نفسها: فيها lazy extractors؟ null = معرفناش نلاقي الحزمة. */
object PackageProbe {
    const val LAZY_ENTRY = "yt_dlp/extractor/lazy_extractors.py"
    private const val CORE_ENTRY = "yt_dlp/__init__.py"

    fun hasLazyExtractors(roots: List<File>, maxDepth: Int = 4): Boolean? {
        var sawPackage = false
        for (root in roots) {
            if (!root.exists()) continue
            val files = root.walkTopDown().maxDepth(maxDepth).filter { it.isFile && it.length() > 200_000 }
            for (f in files) {
                val r = runCatching { inspectZip(f) }.getOrNull() ?: continue
                if (r) return true
                sawPackage = true
            }
            // yt-dlp متفك كمجلد؟
            if (File(root, CORE_ENTRY).isFile || root.walkTopDown().maxDepth(maxDepth).any { it.isFile && it.path.endsWith("/$CORE_ENTRY") }) {
                sawPackage = true
                if (root.walkTopDown().maxDepth(maxDepth + 2).any { it.isFile && it.path.endsWith("/$LAZY_ENTRY") }) return true
            }
        }
        return if (sawPackage) false else null
    }

    /** true = فيه lazy، false = حزمة yt-dlp من غير lazy، null (استثناء) = مش zip أو مش yt-dlp. */
    private fun inspectZip(f: File): Boolean? = ZipFile(f).use { z ->
        when {
            z.getEntry(LAZY_ENTRY) != null -> true
            z.getEntry(CORE_ENTRY) != null -> false
            else -> null
        }
    }

    fun label(v: Boolean?): String = when (v) { true -> "yes"; false -> "no"; null -> "unknown" }
}
