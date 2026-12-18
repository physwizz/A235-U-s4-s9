package com.projectzest.player

import java.nio.ByteBuffer

/*
 * Balance L/R و Mono: دوال pure (java.nio بس، من غير Android) عشان تتختبر على الـ JVM.
 * الـ AudioProcessor الفعلي في [ZestAudioProcessor] بينادي عليها.
 */

/** حالة الصوت المشتركة بين الواجهة والـ processors (بتتقرا من thread الصوت، فالحقول @Volatile). */
object StereoState {
    /** -1 = شمال بس، 0 = في النص، +1 = يمين بس. */
    @Volatile var balance: Float = 0f
    /** true = الشمال واليمين يتدمجوا في قناة واحدة بتطلع من السماعتين. */
    @Volatile var mono: Boolean = false
}

/** رفع ReplayGain الموجب (معامل ضرب >= 1) اللي الـ processor بيطبّقه. بتكتبه الخدمة وبيتقرا من thread الصوت. */
object GainState {
    @Volatile var boost: Float = 1f
}

/** منطقة النص (±5%) بتتعتبر "في النص" عشان السلايدر ميفضلش مايل بالغلط. */
const val BALANCE_SNAP = 0.05f

fun clampBalance(b: Float): Float = if (b.isNaN()) 0f else b.coerceIn(-1f, 1f)

/** قرّب القيمة القريبة من النص للصفر بالظبط. */
fun snapBalance(b: Float): Float = clampBalance(b).let { if (kotlin.math.abs(it) < BALANCE_SNAP) 0f else it }

/** معامل القناة الشمال: بيقل لما الـ balance يميل يمين. */
fun leftGain(balance: Float): Float = 1f - clampBalance(balance).coerceAtLeast(0f)

/** معامل القناة اليمين: بيقل لما الـ balance يميل شمال. */
fun rightGain(balance: Float): Float = 1f + clampBalance(balance).coerceAtMost(0f)

fun isNeutralMix(balance: Float, mono: Boolean): Boolean = !mono && balance == 0f

/** "L 30%" / "R 45%" / "C" للعرض. */
fun balanceLabel(balance: Float): String {
    val b = snapBalance(balance)
    val pct = kotlin.math.round(kotlin.math.abs(b) * 100).toInt()
    return when {
        b == 0f -> "C"
        b < 0f -> "L $pct%"
        else -> "R $pct%"
    }
}

object StereoMix {
    /**
     * PCM 16-bit استريو (interleaved، little-endian): بيقرا كل [src] وبيكتب نفس الحجم في [dst].
     * mono الأول (متوسط القناتين) وبعدين الـ balance. الـ buffers لازم تكون بـ ByteOrder.LITTLE_ENDIAN.
     */
    fun processS16(src: ByteBuffer, dst: ByteBuffer, balance: Float, mono: Boolean) {
        val lg = leftGain(balance)
        val rg = rightGain(balance)
        while (src.remaining() >= 4) {
            val l = src.getShort().toInt()
            val r = src.getShort().toInt()
            val ml: Float
            val mr: Float
            if (mono) {
                val m = (l + r) * 0.5f
                ml = m; mr = m
            } else {
                ml = l.toFloat(); mr = r.toFloat()
            }
            dst.putShort(toS16(ml * lg))
            dst.putShort(toS16(mr * rg))
        }
        // أي بايتات ناقصة (مش المفروض تحصل) بنعدّيها زي ما هي عشان الـ processor ميبلعش بيانات
        while (src.hasRemaining()) dst.put(src.get())
    }

    /** نفس [processS16] لـ PCM float 32-bit استريو. */
    fun processFloat(src: ByteBuffer, dst: ByteBuffer, balance: Float, mono: Boolean) {
        val lg = leftGain(balance)
        val rg = rightGain(balance)
        while (src.remaining() >= 8) {
            val l = src.getFloat()
            val r = src.getFloat()
            if (mono) {
                val m = (l + r) * 0.5f
                dst.putFloat(m * lg)
                dst.putFloat(m * rg)
            } else {
                dst.putFloat(l * lg)
                dst.putFloat(r * rg)
            }
        }
        while (src.hasRemaining()) dst.put(src.get())
    }

    private fun toS16(v: Float): Short = kotlin.math.round(v).toInt().coerceIn(-32768, 32767).toShort()
}

/**
 * رفع الصوت (gain >= 1) في المكان على جزء من buffer، مع soft limiter عشان الذروات ما تتقطّعش (clipping).
 * [from]/[to] مواضع مطلقة في الـ buffer (بيحترم ترتيب بايتات الـ buffer نفسه).
 */
object GainMix {
    /** تحت الـ knee الإشارة بتعدّي زي ما هي (الخط المستقيم)، فوقه بتتضغط بنعومة ناحية 1.0 من غير ما تعدّيها. */
    const val KNEE = 0.8f

    fun softLimit(x: Float): Float {
        val a = kotlin.math.abs(x)
        if (a <= KNEE) return x
        val y = KNEE + (1f - KNEE) * kotlin.math.tanh((a - KNEE) / (1f - KNEE))
        return if (x < 0f) -y else y
    }

    fun applyS16(buf: ByteBuffer, from: Int, to: Int, gain: Float) {
        if (gain == 1f) return
        var i = from
        while (i + 2 <= to) {
            val v = softLimit(buf.getShort(i) / 32768f * gain)
            buf.putShort(i, kotlin.math.round(v * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            i += 2
        }
    }

    fun applyFloat(buf: ByteBuffer, from: Int, to: Int, gain: Float) {
        if (gain == 1f) return
        var i = from
        while (i + 4 <= to) {
            buf.putFloat(i, softLimit(buf.getFloat(i) * gain))
            i += 4
        }
    }
}
