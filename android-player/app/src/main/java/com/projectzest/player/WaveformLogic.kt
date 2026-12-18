package com.projectzest.player

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.sqrt

/*
 * Waveform seek bar: دوال pure (من غير Android). فك التشفير نفسه في [WaveformExtractor].
 * الموجة = [WAVE_BARS] عمود، كل عمود بايت 0..255 (القوة النسبية بعد التطبيع).
 */

const val WAVE_BARS = 160

/** أطول أغنية بنحسب لها موجة (بالمللي ثانية). الكتب الصوتية الطويلة بتفضل على الشريط العادي. */
const val WAVE_MAX_DURATION_MS = 15L * 60_000L

/**
 * بيجمّع عيّنات PCM في [bars] عمود حسب الزمن. كل عمود = RMS لعيّنات الفترة بتاعته (أقرب لإحساس الودن من الـ peak
 * لوحده)، ومعاه الـ peak بنخلط بينهم عشان الموجة متبقاش مسطّحة.
 */
class PeakAccumulator(private val bars: Int, private val totalUs: Long) {
    private val sumSq = DoubleArray(bars)
    private val count = LongArray(bars)
    private val peak = FloatArray(bars)

    /** عيّنة واحدة (-1..1) عند وقت [tUs] (مايكروثانية من أول الملف). */
    fun add(tUs: Long, sample: Float) {
        if (totalUs <= 0) return
        val i = (tUs * bars / totalUs).toInt().coerceIn(0, bars - 1)
        val a = abs(sample)
        sumSq[i] += (a * a).toDouble()
        count[i]++
        if (a > peak[i]) peak[i] = a
    }

    /**
     * يضيف buffer PCM مفكوك (16-bit أو float، interleaved، بترتيب بايتات الـ buffer نفسه) بيبدأ عند [startUs].
     * كل فريم = متوسط القيمة المطلقة للقنوات، وبناخد فريم من كل [stride] (الموجة 160 عمود بس، فمش محتاجين كل عيّنة).
     * مبيحرّكش position الـ buffer.
     */
    fun addPcm(buf: ByteBuffer, float: Boolean, channels: Int, startUs: Long, sampleRate: Int, stride: Int = 8) {
        if (sampleRate <= 0) return
        val ch = channels.coerceAtLeast(1)
        val bytes = if (float) 4 else 2
        val frameBytes = ch * bytes
        val base = buf.position()
        val frames = buf.remaining() / frameBytes
        var f = 0
        while (f < frames) {
            var sum = 0f
            for (c in 0 until ch) {
                val at = base + f * frameBytes + c * bytes
                sum += abs(if (float) buf.getFloat(at) else buf.getShort(at) / 32768f)
            }
            add(startUs + f * 1_000_000L / sampleRate, sum / ch)
            f += stride.coerceAtLeast(1)
        }
    }

    /** النتيجة كـ bytes مطبّعة (أعلى عمود = 255)، أو null لو مفيش ولا عيّنة. */
    fun result(): ByteArray? {
        val v = FloatArray(bars)
        var any = false
        for (i in 0 until bars) {
            if (count[i] == 0L) continue
            any = true
            val rms = sqrt(sumSq[i] / count[i]).toFloat()
            v[i] = 0.6f * rms + 0.4f * peak[i]
        }
        if (!any) return null
        // الأعمدة الفاضية (لو الفك ما غطّاش آخر الملف) بتاخد قيمة اللي قبلها عشان متبانش فجوة
        for (i in 1 until bars) if (count[i] == 0L) v[i] = v[i - 1]
        return normalizeWave(v)
    }
}

/** تطبيع: أعلى قيمة = 255، وجذر تربيعي خفيف عشان الأجزاء الهادية تبان (الودن لوغاريتمية). */
fun normalizeWave(v: FloatArray): ByteArray {
    val mx = v.maxOrNull() ?: 0f
    if (mx <= 0f) return ByteArray(v.size)
    return ByteArray(v.size) { i ->
        val x = sqrt((v[i] / mx).coerceIn(0f, 1f))
        (x * 255f).toInt().coerceIn(0, 255).toByte()
    }
}

/** ارتفاع العمود (0..1) من البايت. */
fun waveHeight(b: Byte): Float = (b.toInt() and 0xFF) / 255f

/** للعرض بس: بيكبّر الفرق بين العالي والواطي (الأغاني المضغوطة أعمدتها بتطلع قريبة من بعض). */
fun stretchWave(v: FloatArray): FloatArray {
    if (v.isEmpty()) return v
    val sorted = v.sortedArray()
    val lo = sorted[sorted.size / 20]
    val range = sorted.last() - lo
    if (range < 0.02f) return FloatArray(v.size) { v[it].coerceAtLeast(0.08f) }
    return FloatArray(v.size) {
        val x = ((v[it] - lo) / range).coerceIn(0f, 1f)
        0.12f + 0.88f * x * kotlin.math.sqrt(x)
    }
}

/** تصغير/تكبير الموجة لـ [n] عمود (أقصى قيمة في كل مجموعة، عشان القمم متضيعش). */
fun resampleWave(src: ByteArray, n: Int): ByteArray {
    if (src.isEmpty() || n <= 0) return ByteArray(maxOf(n, 0))
    return ByteArray(n) { i ->
        val from = (i.toLong() * src.size / n).toInt()
        val to = maxOf(from + 1, ((i + 1).toLong() * src.size / n).toInt()).coerceAtMost(src.size)
        var m = 0
        for (k in from until to) m = maxOf(m, src[k].toInt() and 0xFF)
        m.toByte()
    }
}

/** موضع اللمس (بكسل) -> نسبة 0..1 من العرض. */
fun fractionAt(x: Float, width: Float): Float = if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)

/** نسبة -> وقت بالمللي ثانية. */
fun seekMsAt(fraction: Float, durationMs: Long): Long = (fraction.coerceIn(0f, 1f) * durationMs).toLong().coerceIn(0L, maxOf(durationMs, 0L))

/** هل ننسخ/نحسب موجة للأغنية دي؟ (المدة معروفة ومش أطول من الحد). */
fun waveformSupported(durationMs: Long): Boolean = durationMs in 1..WAVE_MAX_DURATION_MS

/** مفتاح الكاش: الـ id + المدة (لو الملف اتبدّل بنفس الـ id المدة غالبًا بتتغيّر). */
fun waveCacheKey(id: Long, durationMs: Long): String = "w${WAVE_BARS}_${id}_$durationMs"
