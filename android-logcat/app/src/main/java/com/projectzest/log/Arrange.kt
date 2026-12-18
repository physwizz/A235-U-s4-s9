package com.projectzest.log

enum class SortMode { SEVERITY, OLDEST }

/** نوع المشكلة زي ما بيظهر في شريط الملخص وشريط اللون على الكارت. الترتيب هنا = ترتيب الظهور في الملخص. */
enum class Bucket(private val ar: String, private val en: String) {
    CRASH("كراش", "Crash"), ANR("ANR", "ANR"), KERNEL("كيرنل", "Kernel"), SYSTEM("نظام", "System"), PERF("أداء", "Performance");

    val label: String get() = tr(ar, en)
}

/** مشاكل تطبيق (أو "بدون package") بالترتيب اللي جت بيه. */
class PkgGroup(val pkg: String, val items: List<Finding>)

/** ترتيب وفلترة النتائج + تحديد أسطر كودك في الـ trace (منطق صافي بدون أندرويد عشان يتختبر). */
object Arrange {
    /** SEVERITY: الأخطر أولاً (ثم حسب مكانه في اللوج). OLDEST: الأقدم في اللوج أولاً. */
    fun apply(r: List<Finding>, sort: SortMode, group: String?): List<Finding> {
        val g = if (group == null) r else r.filter { it.group == group }
        return when (sort) {
            SortMode.SEVERITY -> g.sortedWith(compareBy({ it.severity }, { it.index }))
            SortMode.OLDEST -> g.sortedWith(compareBy({ it.index }, { it.severity }))
        }
    }

    /** فلتر بالـ package وبحث نصي في العنوان/الرسالة/الـ trace/السبب. */
    fun refine(r: List<Finding>, q: String, pkg: String?): List<Finding> = r.filter { f ->
        (pkg == null || f.pkg == pkg) &&
            (q.isBlank() || listOf(f.title, f.message, f.trace, f.kind, f.why, f.frame.orEmpty()).any { it.contains(q.trim(), true) })
    }

    /** نفس الـ trace من غير أسطر frames النظام. */
    fun hideSystem(trace: String): String =
        trace.lines().filterNot { it.trim().startsWith("at ") && Analyzer.isSystemFrame(it) }.joinToString("\n")

    /** المجموعات الموجودة فعلاً مع العدد، الأخطر أولاً. */
    fun groups(r: List<Finding>): List<Pair<String, Int>> =
        r.sortedBy { it.severity }.map { it.group }.distinct().map { g -> g to r.count { it.group == g } }

    /** الكيرنل له نوع مستقل (أغلبه بيجي بـ severity كراش أو نظام، فالنوع بيتحدد من الـ kind). */
    fun bucket(f: Finding): Bucket {
        val k = f.kind
        if (k.startsWith("Kernel") || k.startsWith("Watchdog") || k == "حلقة خدمة init" || k == "نفاد الذاكرة" || k == "init service loop" || k == "Out of memory") return Bucket.KERNEL // NOI18N
        return when (f.severity) {
            SEV_CRASH -> Bucket.CRASH
            SEV_HANG -> Bucket.ANR
            SEV_SYSTEM -> Bucket.SYSTEM
            else -> Bucket.PERF
        }
    }

    /** عدد المشاكل في كل نوع (الموجود بس)، بترتيب [Bucket]. */
    fun buckets(r: List<Finding>): List<Pair<Bucket, Int>> {
        val counts = r.groupingBy { bucket(it) }.eachCount()
        return Bucket.values().mapNotNull { b -> counts[b]?.let { b to it } }
    }

    /** سطر الملخص: "٥ مشاكل: ٢ كراش، ٢ ANR، ١ كيرنل". فاضي لو مفيش نتايج. */
    fun summary(r: List<Finding>): String {
        if (r.isEmpty()) return ""
        val head = ArText.digits(r.size) + if (r.size == 1) tr(" مشكلة", " issue") else tr(" مشاكل", " issues")
        return head + ": " + buckets(r).joinToString(tr("، ", ", ")) { (b, n) -> "${ArText.digits(n)} ${b.label}" }
    }

    /** التجميع حسب التطبيق مفيد بس لما فيه أكتر من package واحد في النتايج. */
    fun needsPkgGroups(r: List<Finding>): Boolean = r.map { it.pkg }.filter { it.isNotBlank() }.distinct().size > 1

    /** نفس الترتيب الجاي (بعد الفرز) متجمّع حسب الـ package. أول ظهور بيحدد ترتيب المجموعة. */
    fun byPackage(r: List<Finding>): List<PkgGroup> =
        r.groupBy { it.pkg }.map { (p, items) -> PkgGroup(p, items) }

    /** سطر في الـ trace يعتبر "كودك": frame جافا مش من النظام، أو frame native جوه مجلد التطبيق. */
    fun isOwnLine(line: String, pkg: String): Boolean {
        val t = line.trim()
        if (t.startsWith("at ")) return !Analyzer.isSystemFrame(t)
        return pkg.isNotBlank() && t.startsWith("#") && t.contains(pkg)
    }
}
