package com.projectzest.player

import kotlin.math.pow

/*
 * دوال pure (من غير Android) للـ fade بين الأغاني، تطبيع الصوت (ReplayGain)، وسجل التشغيل.
 */

// ───────── Fade / Crossfade ─────────

/** خيارات مدة الـ fade بالثواني (0 = مقفول). */
val FADE_OPTIONS_SEC = listOf(0, 2, 4, 6, 8)

/**
 * معامل الصوت (0..1) حسب مكاننا في الأغنية: بيطلع تدريجيًا في أول [fadeMs] وينزل تدريجيًا في آخر [fadeMs].
 * الأغاني القصيرة بتاخد fade أقصر (تلت المدة بالكتير) عشان متفضلش واطية طول الوقت.
 */
fun fadeFactor(posMs: Long, durMs: Long, fadeMs: Long): Float {
    if (fadeMs <= 0 || durMs <= 0) return 1f
    val f = minOf(fadeMs, durMs / 3).coerceAtLeast(1)
    val up = posMs.coerceAtLeast(0).toFloat() / f
    val down = (durMs - posMs).coerceAtLeast(0).toFloat() / f
    val x = minOf(1f, up, down).coerceIn(0f, 1f)
    return x * x   // منحنى مربّع: أنعم على الودن من الخط المستقيم
}

// ───────── Fade-out مؤقّت النوم ─────────

/** آخر كام ثانية قبل ما مؤقّت النوم يوقّف التشغيل بيتخفّت فيها الصوت تدريجيًا. */
const val SLEEP_FADE_MS = 15_000L

/** معامل الصوت (0..1) لمؤقّت النوم: 1 لو مفيش مؤقّت أو لسه بدري، وبينزل لـ 0 مع آخر [fadeMs]. */
fun sleepFadeFactor(remainingMs: Long?, fadeMs: Long = SLEEP_FADE_MS): Float {
    if (remainingMs == null || fadeMs <= 0 || remainingMs >= fadeMs) return 1f
    val x = (remainingMs.coerceAtLeast(0).toFloat() / fadeMs).coerceIn(0f, 1f)
    return x * x
}

// ───────── ReplayGain ─────────

/** "-6.54 dB" / "+3,2" / " -1 " -> الرقم بالديسيبل. null لو مش مفهوم أو غير منطقي (أكتر من 30 dB). */
fun parseGainDb(raw: String?): Double? {
    val s = raw?.trim()?.replace(',', '.') ?: return null
    val v = Regex("[+-]?\\d+(?:\\.\\d+)?").find(s)?.value?.toDoubleOrNull() ?: return null
    return v.takeIf { kotlin.math.abs(it) <= 30.0 }
}

/** R128_TRACK_GAIN (Opus) رقم Q7.8 نسبةً لـ -23 LUFS؛ ReplayGain مرجعه -18 LUFS، فبنزوّد 5 dB. */
fun r128ToDb(q78: Int): Double = q78 / 256.0 + 5.0

/**
 * الـ gain بالديسيبل -> معامل صوت. ExoPlayer بيقبل صوت لحد 1.0 بس، فالتطبيع بيخفّض الأغاني العالية
 * ومبيرفعش الواطية (أي gain موجب بيفضل 1.0 هنا؛ الرفع بيحصل في [boostFactor] جوّه الـ AudioProcessor). null (مفيش tag) = من غير تغيير.
 */
fun gainVolume(db: Double?): Float {
    if (db == null) return 1f
    return 10.0.pow(db / 20.0).coerceIn(0.03, 1.0).toFloat()
}

/** أقصى رفع (dB) لـ ReplayGain الموجب. أكتر من كده الـ limiter بيبتدي يغيّر طابع الصوت. */
const val MAX_BOOST_DB = 12.0

/**
 * الجزء الموجب من الـ gain كمعامل ضرب (>= 1) بيتطبّق جوّه الـ AudioProcessor ([ZestAudioProcessor])،
 * لأن ExoPlayer.volume ما بيعدّيش 1.0. الأغاني الواطية (gain موجب) بتترفع لحد [MAX_BOOST_DB]، وأي gain سالب أو
 * مفيش tag = 1 (من غير رفع؛ الخفض بيحصل في [gainVolume]).
 */
fun boostFactor(db: Double?): Float {
    if (db == null || db <= 0.0) return 1f
    return 10.0.pow(db.coerceAtMost(MAX_BOOST_DB) / 20.0).toFloat()
}

// ───────── سجل التشغيل ─────────

const val HISTORY_MAX = 100

/** الأغنية بتروح أول السجل، ولو كانت موجودة قبل كده بتتشال من مكانها القديم. */
fun pushHistory(list: List<Long>, id: Long, max: Int = HISTORY_MAX): List<Long> =
    (listOf(id) + list.filter { it != id }).take(max)

// ───────── مكان الوقوف للملفات الطويلة (بودكاست / كتب صوتية) ─────────

/** أقل مدة نعتبر عندها الملف "طويل" ونفتكر مكان الوقوف فيه (20 دقيقة). */
const val LONG_FORM_MS = 20 * 60_000L

/** أول كام ثانية وآخر كام ثانية مش بنكمّل منهم (أول 10 ثواني = كأنه ما بدأش، وآخر 15 ثانية = خلّصه). */
private const val RESUME_MIN_MS = 10_000L
private const val RESUME_END_MARGIN_MS = 15_000L

fun isLongForm(durationMs: Long): Boolean = durationMs >= LONG_FORM_MS

/**
 * المكان اللي نكمّل منه: [savedMs] لو منطقي، وإلا 0 (ابدأ من الأول).
 * بيرجّع 0 لو المكان أقل من 10 ثواني، أو قريب من النهاية (لو المدة [durationMs] معروفة).
 */
fun resumePositionFor(savedMs: Long, durationMs: Long): Long {
    if (savedMs < RESUME_MIN_MS) return 0L
    if (durationMs > 0 && savedMs > durationMs - RESUME_END_MARGIN_MS) return 0L
    return savedMs
}

fun encodeLongPos(positionMs: Long, durationMs: Long): String = "$positionMs|$durationMs"

fun decodeLongPos(s: String?): Pair<Long, Long>? {
    val parts = s?.split('|') ?: return null
    if (parts.size != 2) return null
    val pos = parts[0].toLongOrNull() ?: return null
    val dur = parts[1].toLongOrNull() ?: return null
    return if (pos >= 0 && dur >= 0) pos to dur else null
}
