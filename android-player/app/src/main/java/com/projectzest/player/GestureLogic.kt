package com.projectzest.player

import kotlin.math.roundToInt

/*
 * منطق pure لإيماءات شاشة التشغيل (متختبر بـ JUnit).
 */

/** مناطق الضغطتين (double tap) على الغلاف: ثلث شمال = ترجيع، ثلث يمين = تقديم، النص = مفضّلة. */
enum class SeekZone { BACK, FAVORITE, FORWARD }

fun seekZone(x: Float, width: Float): SeekZone {
    if (width <= 0f) return SeekZone.FAVORITE
    val f = x / width
    return when {
        f < 1f / 3f -> SeekZone.BACK
        f > 2f / 3f -> SeekZone.FORWARD
        else -> SeekZone.FAVORITE
    }
}

/** السحب الرأسي في آخر ربع الغلاف اليمين = تحكّم في الصوت، وغير كده سحب لتحت = إغلاق. */
fun isVolumeZone(x: Float, width: Float): Boolean = width > 0f && x > width * 0.75f

/**
 * الصوت الجديد من سحب رأسي: السحب لفوق ([dragPx] سالب) بيرفع، ولتحت بيخفض.
 * 80% من ارتفاع الغلاف = المدى كله، والنتيجة بتتقصّ على 0..[maxVol].
 */
fun volumeFromDrag(startVol: Int, maxVol: Int, dragPx: Float, heightPx: Float): Int {
    if (maxVol <= 0 || heightPx <= 0f) return startVol.coerceAtLeast(0)
    val delta = -dragPx / (heightPx * 0.8f) * maxVol
    return (startVol + delta).roundToInt().coerceIn(0, maxVol)
}

fun volumePercent(vol: Int, maxVol: Int): Int = if (maxVol <= 0) 0 else (vol * 100 / maxVol).coerceIn(0, 100)
