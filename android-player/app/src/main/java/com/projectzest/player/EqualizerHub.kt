package com.projectzest.player

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow

data class EqInfo(val minMb: Int, val maxMb: Int, val freqsHz: List<Int>)

/**
 * الـ Equalizer بتاع النظام مربوط بـ audioSessionId بتاع ExoPlayer.
 * الخدمة بتعمله attach، والواجهة بتقرا الـ flows وتنادي setEnabled/setLevel.
 * لو الجهاز مش بيدعمه، info بتفضل null والواجهة بتخفي الزرار.
 */
object EqualizerHub {
    val info = MutableStateFlow<EqInfo?>(null)
    val enabled = MutableStateFlow(false)
    val levels = MutableStateFlow<List<Int>>(emptyList())
    /** الـ preset المختار حاليًا؛ بيبقى null أول ما المستخدم يحرّك سلايدر بإيده. */
    val preset = MutableStateFlow<Preset?>(null)

    /** قوة الـ Bass Boost من 0 لـ 1000 (0 = مقفول). */
    val bass = MutableStateFlow(0)
    /** null = الجهاز مش بيدعم Bass Boost. */
    val bassSupported = MutableStateFlow(false)
    private var bb: BassBoost? = null

    /** Loudness boost بالـ mB من 0 لـ 1000 (يعني لحد +10dB). 0 = مقفول. */
    val loud = MutableStateFlow(0)
    val loudSupported = MutableStateFlow(false)
    private var le: LoudnessEnhancer? = null

    /** توسيع الاستريو (Virtualizer) من 0 لـ 1000. 0 = مقفول. */
    val virt = MutableStateFlow(0)
    val virtSupported = MutableStateFlow(false)
    private var vz: Virtualizer? = null

    /** presets المخصّصة (محفوظة في prefs، بتتحمّل أول attach). */
    val custom = MutableStateFlow<List<CustomPreset>>(emptyList())
    /** اسم الـ preset المخصّص المختار حاليًا (null لو مفيش أو لو المستخدم حرّك سلايدر). */
    val customName = MutableStateFlow<String?>(null)
    /** نوع الخرج الحالي وربط كل خرج بـ preset ("b:BASS" / "c:Name"). */
    val output = MutableStateFlow(OutputKind.SPEAKER)
    val outputAssign = MutableStateFlow<Map<OutputKind, String>>(emptyMap())

    private var eq: Equalizer? = null
    private var prefs: SharedPreferences? = null

    fun attach(ctx: Context, sessionId: Int) {
        if (sessionId == 0) return   // 0 = مفيش session (والـ session 0 هو الـ global mix، مش عايزينه)
        release()
        val p = ctx.getSharedPreferences("zest_player_eq", Context.MODE_PRIVATE)
        prefs = p
        try {
            val e = Equalizer(0, sessionId)
            val n = e.numberOfBands.toInt()
            val range = e.bandLevelRange
            val lo = range[0].toInt()
            val hi = range[1].toInt()
            val saved = decodeLevels(p.getString("levels", null))
            val lv = List(n) { i -> (saved.getOrNull(i) ?: 0).coerceIn(lo, hi) }
            lv.forEachIndexed { i, l -> e.setBandLevel(i.toShort(), l.toShort()) }
            val on = p.getBoolean("enabled", false)
            e.setEnabled(on)
            eq = e
            try {
                val b = BassBoost(0, sessionId)
                bb = b
                bassSupported.value = b.strengthSupported
                val st = p.getInt("bass", 0).coerceIn(0, 1000)
                if (b.strengthSupported) b.setStrength(st.toShort())
                b.enabled = st > 0
                bass.value = if (b.strengthSupported) st else 0
            } catch (ex: Exception) { bb = null; bassSupported.value = false }
            try {
                val l = LoudnessEnhancer(sessionId)
                le = l
                val g = p.getInt("loud", 0).coerceIn(0, 1000)
                l.setTargetGain(g)
                l.enabled = g > 0
                loud.value = g
                loudSupported.value = true
            } catch (ex: Exception) { le = null; loudSupported.value = false }
            try {
                val v = Virtualizer(0, sessionId)
                vz = v
                virtSupported.value = v.strengthSupported
                val st = p.getInt("virt", 0).coerceIn(0, 1000)
                if (v.strengthSupported) v.setStrength(st.toShort())
                v.enabled = st > 0
                virt.value = if (v.strengthSupported) st else 0
            } catch (ex: Exception) { vz = null; virtSupported.value = false }
            levels.value = lv
            enabled.value = on
            preset.value = Preset.entries.firstOrNull { it.name == p.getString("preset", null) }
            customName.value = p.getString("custom_name", null)
            custom.value = decodeCustomPresets(p.getString("custom_presets", null))
            outputAssign.value = decodeOutputAssign(p.getString("out_assign", null))
            info.value = EqInfo(lo, hi, List(n) { i -> e.getCenterFreq(i.toShort()) / 1000 })
            applyForOutput()
        } catch (ex: Exception) {
            eq = null
            info.value = null
        }
    }

    fun setEnabled(on: Boolean) {
        val e = eq ?: return
        try { e.setEnabled(on); enabled.value = on } catch (ex: Exception) { return }
        persist()
    }

    /** بيتطبّق فورًا؛ الحفظ في [persist] لما السلايدر يخلص. */
    fun setLevel(band: Int, mb: Int) {
        val e = eq ?: return
        val i = info.value ?: return
        if (band !in levels.value.indices) return
        val v = mb.coerceIn(i.minMb, i.maxMb)
        try { e.setBandLevel(band.toShort(), v.toShort()) } catch (ex: Exception) { return }
        levels.value = levels.value.toMutableList().also { it[band] = v }
        preset.value = null
        customName.value = null
    }

    /** Presets: منحنى بنسب من أقصى مدى (-1..1) على الترددات من الباس للتريبل، بيتوزّع على عدد باندات الجهاز. */
    enum class Preset(val curve: List<Float>) {
        FLAT(listOf(0f, 0f)),
        BASS(listOf(0.7f, 0.45f, 0f, 0f, 0f)),
        VOCAL(listOf(-0.25f, 0f, 0.5f, 0.4f, 0f)),
        ROCK(listOf(0.5f, 0.25f, -0.2f, 0.3f, 0.55f)),
        TREBLE(listOf(0f, 0f, 0f, 0.35f, 0.7f)),
    }

    fun applyPreset(p: Preset) {
        val i = info.value ?: return
        val n = levels.value.size
        if (n == 0) return
        for (b in 0 until n) {
            val pos = if (n == 1) 0f else b.toFloat() / (n - 1) * (p.curve.size - 1)
            val lo = pos.toInt().coerceIn(0, p.curve.size - 1)
            val hi = (lo + 1).coerceAtMost(p.curve.size - 1)
            val f = p.curve[lo] + (p.curve[hi] - p.curve[lo]) * (pos - lo)
            val mb = if (f >= 0) (f * i.maxMb).toInt() else (-f * i.minMb).toInt()
            setLevel(b, mb)
        }
        preset.value = p
        customName.value = null
        if (!enabled.value) setEnabled(true)
        persist()
    }

    /** يطبّق preset مخصّص (بيتعدّل عدد الباندات لو الجهاز مختلف). */
    fun applyCustom(cp: CustomPreset) {
        val i = info.value ?: return
        if (levels.value.isEmpty()) return
        resampleLevels(cp.levels, levels.value.size).forEachIndexed { b, mb -> setLevel(b, mb.coerceIn(i.minMb, i.maxMb)) }
        preset.value = null
        customName.value = cp.name
        if (!enabled.value) setEnabled(true)
        persist()
    }

    /** يحفظ المستويات الحالية كـ preset مخصّص باسم [name] ويختاره. بيرجّع الاسم النظيف أو null لو فاضي/القايمة مليانة. */
    fun saveCurrentAsCustom(name: String): String? {
        val clean = cleanPresetName(name)
        if (clean.isEmpty() || levels.value.isEmpty()) return null
        val next = upsertPreset(custom.value, CustomPreset(clean, levels.value))
        if (next == custom.value) return null
        custom.value = next
        customName.value = next.first { it.name.equals(clean, ignoreCase = true) }.name
        preset.value = null
        persist()
        return customName.value
    }

    fun deleteCustom(name: String) {
        custom.value = custom.value.filterNot { it.name.equals(name, ignoreCase = true) }
        if (customName.value.equals(name, ignoreCase = true)) customName.value = null
        // أي خرج كان مربوط بالـ preset ده بيتفك
        outputAssign.value = outputAssign.value.filterValues { it != customKey(name) }
        persist()
    }

    /** المفتاح الحالي ("b:BASS"/"c:Name") للـ preset المختار، أو null لو المستويات معدّلة يدويًا. */
    fun currentKey(): String? = customName.value?.let { customKey(it) } ?: preset.value?.let { builtinKey(it.name) }

    /** يربط الخرج الحالي بـ [key] (أو يفكّ الربط لو null) ويحفظ. */
    fun assignCurrentOutput(key: String?) {
        outputAssign.value = if (key == null) outputAssign.value - output.value else outputAssign.value + (output.value to key)
        persist()
    }

    /** الخدمة بتنادي ده لما نوع الخرج يتغيّر (سماعة اتوصلت/اتفصلت، بلوتوث...). لو للخرج ده preset مربوط بيتطبّق. */
    fun setOutput(kind: OutputKind) {
        if (output.value == kind) return
        output.value = kind
        applyForOutput()
    }

    private fun applyForOutput() {
        val key = outputAssign.value[output.value] ?: return
        if (eq == null) return
        when {
            key.startsWith("b:") -> Preset.entries.firstOrNull { it.name == key.drop(2) }?.let { applyPreset(it) }
            key.startsWith("c:") -> custom.value.firstOrNull { it.name.equals(key.drop(2), ignoreCase = true) }?.let { applyCustom(it) }
        }
    }

    fun setBass(strength: Int) {
        val b = bb ?: return
        val v = strength.coerceIn(0, 1000)
        try { if (b.strengthSupported) b.setStrength(v.toShort()); b.enabled = v > 0 } catch (ex: Exception) { return }
        bass.value = v
    }

    fun setLoud(mb: Int) {
        val l = le ?: return
        val v = mb.coerceIn(0, 1000)
        try { l.setTargetGain(v); l.enabled = v > 0 } catch (ex: Exception) { return }
        loud.value = v
    }

    fun setVirt(strength: Int) {
        val z = vz ?: return
        val v = strength.coerceIn(0, 1000)
        try { if (z.strengthSupported) z.setStrength(v.toShort()); z.enabled = v > 0 } catch (ex: Exception) { return }
        virt.value = v
    }

    fun reset() {
        setBass(0)
        setLoud(0)
        setVirt(0)
        levels.value.indices.forEach { setLevel(it, 0) }
        preset.value = Preset.FLAT
        customName.value = null
        persist()
    }

    fun persist() {
        prefs?.edit()?.putString("levels", encodeLevels(levels.value))?.putBoolean("enabled", enabled.value)?.putInt("bass", bass.value)?.putInt("loud", loud.value)?.putInt("virt", virt.value)?.putString("preset", preset.value?.name)
            ?.putString("custom_name", customName.value)?.putString("custom_presets", encodeCustomPresets(custom.value))
            ?.putString("out_assign", encodeOutputAssign(outputAssign.value))?.apply()
    }

    fun release() {
        try { eq?.release() } catch (ex: Exception) { /* already released */ }
        eq = null
        info.value = null
        try { bb?.release() } catch (ex: Exception) { /* already released */ }
        bb = null
        bassSupported.value = false
        try { le?.release() } catch (ex: Exception) { /* already released */ }
        le = null
        loudSupported.value = false
        try { vz?.release() } catch (ex: Exception) { /* already released */ }
        vz = null
        virtSupported.value = false
    }
}
