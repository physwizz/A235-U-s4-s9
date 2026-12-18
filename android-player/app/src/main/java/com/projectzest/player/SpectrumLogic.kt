package com.projectzest.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Visualizer خفيف من غير صلاحية RECORD_AUDIO: بدل Visualizer API (اللي بيطلب الميكروفون) بنسحب عيّنات الصوت
 * من الـ AudioProcessor نفسه ([AudioTap]) ونعمل FFT بنفسنا. كله pure (من غير Android) فبيتختبر على الـ JVM.
 */

/** حلقة عيّنات mono (متوسط القنوات) بتتكتب من thread الصوت وبتتقرا من الواجهة. التسابق هنا مش مؤثر على الرسم. */
object AudioTap {
    private const val SIZE = 1 shl 16   // 65536 عيّنة (~1.4 ثانية على 48kHz)
    private const val MASK = SIZE - 1
    private val ring = FloatArray(SIZE)
    @Volatile private var head = 0L
    @Volatile var sampleRate: Int = 44100

    /** الـ processor بيكتب بس لما الـ visualizer ظاهر (بيوفّر CPU). */
    @Volatile var enabled: Boolean = false
        private set
    private var users = 0

    /** أكتر من جهة ممكن تحتاج العيّنات (الـ visualizer + الثيم المتحرك): كل واحدة بتعمل acquire وبعدين release. */
    @Synchronized fun acquire() { users++; enabled = true }

    @Synchronized fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) { enabled = false; clear() }
    }

    /** تأخير الصوت من الـ processor لحد السماعة (AudioTrack buffer)، بنقرا الرسم متأخّر بالقدر ده عشان يتزامن. */
    @Volatile var latencyMs: Int = 180

    fun write(sample: Float) {
        val h = head
        ring[(h and MASK.toLong()).toInt()] = sample
        head = h + 1
    }

    fun clear() {
        java.util.Arrays.fill(ring, 0f)
        head = 0L
    }

    /** آخر [n] عيّنة منتهية قبل الـ head بـ [latencyMs]. بترجّع أصفار لو لسه مفيش بيانات كفاية. */
    fun snapshot(n: Int, out: FloatArray = FloatArray(n)): FloatArray {
        val h = head
        val lag = (latencyMs.toLong() * sampleRate / 1000).coerceIn(0L, (SIZE - n - 1).toLong())
        val end = h - lag
        for (i in 0 until n) {
            val idx = end - n + i
            out[i] = if (idx < 0) 0f else ring[(idx and MASK.toLong()).toInt()]
        }
        return out
    }
}

/** FFT radix-2 في المكان. [re] و[im] نفس الطول وقوة اتنين. */
fun fft(re: FloatArray, im: FloatArray) {
    val n = re.size
    require(n > 0 && (n and (n - 1)) == 0 && im.size == n) { "FFT size must be a power of two" }
    // bit-reversal
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j xor bit
        if (i < j) {
            val tr = re[i]; re[i] = re[j]; re[j] = tr
            val ti = im[i]; im[i] = im[j]; im[j] = ti
        }
    }
    var len = 2
    while (len <= n) {
        val ang = -2.0 * PI / len
        val wr = cos(ang).toFloat()
        val wi = sin(ang).toFloat()
        var i = 0
        while (i < n) {
            var cr = 1f
            var ci = 0f
            for (k in 0 until len / 2) {
                val a = i + k
                val b = a + len / 2
                val xr = re[b] * cr - im[b] * ci
                val xi = re[b] * ci + im[b] * cr
                re[b] = re[a] - xr; im[b] = im[a] - xi
                re[a] += xr; im[a] += xi
                val ncr = cr * wr - ci * wi
                ci = cr * wi + ci * wr
                cr = ncr
            }
            i += len
        }
        len = len shl 1
    }
}

/** Hann window جاهز (بيتحسب مرة لكل حجم). */
fun hannWindow(n: Int): FloatArray = FloatArray(n) { (0.5 - 0.5 * cos(2.0 * PI * it / (n - 1))).toFloat() }

/**
 * حدود الباندات: [bands]+1 تردد (Hz) موزّعة لوغاريتميًا من [minHz] لـ min([maxHz], نص الـ sampleRate).
 * الودن بتسمع بالنسبة (أوكتافات) فالتوزيع اللوغاريتمي هو اللي بيبان طبيعي.
 */
fun bandEdges(bands: Int, sampleRate: Int, minHz: Float = 40f, maxHz: Float = 16000f): FloatArray {
    val top = min(maxHz, sampleRate / 2f - 1f).coerceAtLeast(minHz * 2)
    return FloatArray(bands + 1) { i -> minHz * (top / minHz).pow(i.toFloat() / bands) }
}

/** حجم نافذة الـ FFT للـ visualizer: 4096 عيّنة (~93ms على 44.1kHz، دقة ~10.8Hz لكل bin). */
const val SPECTRUM_FFT_SIZE = 4096

/**
 * محلّل طيف قابل لإعادة الاستخدام: كل الـ buffers (window / re / im / حدود الباندات) بتتحجز مرة واحدة،
 * فاستدعاء [analyze] كل فريم مبيعملش allocations (مهم عشان الـ GC ميسبّبش تقطيع في الرسم).
 * مش thread-safe: استخدمه من thread واحد.
 *
 * بنطبّق Hann window ونعمل FFT ونجمع أكبر مقدار في كل باند ونحوّله لديسيبل بين floorDb و0.
 * الباندات الواطية (أضيق من bin واحد) بناخد لها قيمة مستكمَلة (interpolated) بين أقرب bin-ين، عشان أول
 * الأعمدة ميتكرّروش بنفس القيمة زي ما كان بيحصل لما كل الباندات دي كانت بتقع في bin واحد.
 */
class SpectrumAnalyzer(val size: Int = SPECTRUM_FFT_SIZE) {
    init { require(size > 0 && (size and (size - 1)) == 0) { "size must be a power of two" } }

    private val window = hannWindow(size)
    private val re = FloatArray(size)
    private val im = FloatArray(size)
    private var edgesBands = -1
    private var edgesRate = -1
    private var edges = FloatArray(0)

    private fun mag(k: Int, norm: Float): Float {
        val i = k.coerceIn(1, size / 2 - 1)
        return sqrt(re[i] * re[i] + im[i] * im[i]) / norm
    }

    /** يملا [out] (حجمه = عدد الباندات) بقيم 0..1 من آخر [size] عيّنة في [samples]. */
    fun analyze(samples: FloatArray, sampleRate: Int, out: FloatArray, floorDb: Float = -60f) {
        require(samples.size >= size) { "need at least $size samples" }
        val bands = out.size
        for (i in 0 until size) { re[i] = samples[i] * window[i]; im[i] = 0f }
        fft(re, im)
        if (bands != edgesBands || sampleRate != edgesRate) {
            edges = bandEdges(bands, sampleRate); edgesBands = bands; edgesRate = sampleRate
        }
        val binHz = sampleRate.toFloat() / size
        // سعة موجة جيب بسعة 1 بعد Hann window = size/4 في الـ bin: بنطبّع عليها
        val norm = size / 4f
        val maxBin = size / 2 - 1
        for (b in 0 until bands) {
            val loF = edges[b] / binHz
            val hiF = edges[b + 1] / binHz
            val lo = max(1, kotlin.math.ceil(loF.toDouble()).toInt())
            val hi = min(maxBin, kotlin.math.floor(hiF.toDouble()).toInt())
            val peak: Float = if (hi >= lo) {
                var p = 0f
                for (k in lo..hi) { val m = mag(k, norm); if (m > p) p = m }
                p
            } else {
                // الباند أضيق من bin: قيمة مستكمَلة عند مركزه
                val c = ((loF + hiF) * 0.5f).coerceIn(1f, maxBin.toFloat())
                val k0 = c.toInt()
                val frac = c - k0
                mag(k0, norm) * (1f - frac) + mag(k0 + 1, norm) * frac
            }
            val db = if (peak <= 1e-9f) floorDb else (20f * log10(peak)).coerceAtLeast(floorDb)
            out[b] = ((db - floorDb) / -floorDb).coerceIn(0f, 1f)
        }
    }
}

/**
 * نسخة سهلة (بتحجز مصفوفات جديدة) لو مش محتاج الأداء: طيف [bands] باند (0..1) من [samples] (حجمها قوة اتنين).
 * الـ visualizer نفسه بيستخدم [SpectrumAnalyzer] مباشرة.
 */
fun spectrumBands(
    samples: FloatArray, sampleRate: Int, bands: Int, floorDb: Float = -60f,
): FloatArray {
    val out = FloatArray(bands)
    SpectrumAnalyzer(samples.size).analyze(samples, sampleRate, out, floorDb)
    return out
}

/** تنعيم الحركة: بيطلع بسرعة (attack) وينزل بالراحة (release) عشان الأعمدة متتهزّش. بيعدّل [prev] ويرجّعه. */
fun smoothBands(prev: FloatArray, next: FloatArray, attack: Float = 0.6f, release: Float = 0.15f): FloatArray {
    for (i in prev.indices) {
        val t = next.getOrElse(i) { 0f }
        val k = if (t > prev[i]) attack else release
        prev[i] += (t - prev[i]) * k
    }
    return prev
}
