package com.projectzest.player

import kotlinx.coroutines.flow.MutableStateFlow

/** نطاق تكرار A-B بالمللي ثانية (-1 = مش متحدد). */
data class AbRange(val a: Long = -1, val b: Long = -1) {
    val hasA: Boolean get() = a >= 0
    val active: Boolean get() = a >= 0 && b > a
}

const val AB_MIN_GAP_MS = 500L

/** لو المستخدم سحب السلايدر لبعيد بعد B، منرجّعوش غصب: بنرجع لـ A بس لو عدّينا B بشوية. */
const val AB_WINDOW_MS = 2_000L

/** الضغطة الجاية على زرار A-B: A ثم B ثم مسح. */
fun nextAb(cur: AbRange, posMs: Long): AbRange = when {
    cur.active -> AbRange()
    !cur.hasA -> AbRange(a = posMs.coerceAtLeast(0))
    posMs - cur.a < AB_MIN_GAP_MS -> AbRange()   // B قريبة جدًا من A: نبدأ من الأول
    else -> AbRange(cur.a, posMs)
}

/** منطق قديم (polling كل 100ms). الخدمة دلوقتي بتستخدم رسالة ExoPlayer عند B، والدالة دي فضلت للاختبارات بس. */
fun abSeekTarget(r: AbRange, posMs: Long): Long? =
    if (r.active && posMs >= r.b && posMs < r.b + AB_WINDOW_MS) r.a else null

/** حالة التكرار. الخدمة هي اللي بتنفّذ القفز (عشان يشتغل والشاشة مقفولة)، والواجهة بتغيّرها وبتعرضها. */
object AbLoop {
    val range = MutableStateFlow(AbRange())
    fun clear() { range.value = AbRange() }
}
