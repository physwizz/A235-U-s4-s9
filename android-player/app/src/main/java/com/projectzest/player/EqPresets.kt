package com.projectzest.player

import kotlin.math.roundToInt

/*
 * دوال pure (من غير Android) لـ presets الـ EQ المخصّصة وربط preset بنوع الخرج (سماعة/بلوتوث/...).
 */

/** preset مخصّص: اسم + مستوى كل باند بالـ millibel. */
data class CustomPreset(val name: String, val levels: List<Int>)

/** نوع الخرج الحالي للصوت. الترتيب هنا = أولوية الاختيار لو أكتر من خرج متوصّل (الأعلى أولًا). */
enum class OutputKind { BLUETOOTH, USB, WIRED, SPEAKER, OTHER }

/** أول نوع متوصّل حسب الأولوية (بلوتوث > USB > سلكي > سبيكر). لو مفيش أي حاجة = SPEAKER. */
fun pickOutput(connected: Set<OutputKind>): OutputKind =
    OutputKind.entries.firstOrNull { it in connected && it != OutputKind.OTHER } ?: if (OutputKind.OTHER in connected) OutputKind.OTHER else OutputKind.SPEAKER

fun outputKindOf(name: String?): OutputKind? = OutputKind.entries.firstOrNull { it.name == name }

/** اسم preset نظيف: من غير سطر جديد/tab، بحد أقصى 24 حرف. */
fun cleanPresetName(n: String): String = n.replace(Regex("[\\r\\n\\t]+"), " ").trim().take(24)

/** "اسم<TAB>l1,l2,..." سطر لكل preset. */
fun encodeCustomPresets(list: List<CustomPreset>): String =
    list.filter { cleanPresetName(it.name).isNotEmpty() }.joinToString("\n") { cleanPresetName(it.name) + "\t" + encodeLevels(it.levels) }

fun decodeCustomPresets(s: String?): List<CustomPreset> {
    val out = LinkedHashMap<String, CustomPreset>()
    for (line in s.orEmpty().lineSequence()) {
        val i = line.indexOf('\t')
        if (i <= 0) continue
        val name = cleanPresetName(line.substring(0, i))
        val lv = decodeLevels(line.substring(i + 1))
        if (name.isNotEmpty() && lv.isNotEmpty()) out[name.lowercase()] = CustomPreset(name, lv)
    }
    return out.values.toList()
}

/** يضيف أو يستبدل (بنفس الاسم من غير حساسية للحروف) preset ويرجّع القايمة الجديدة. بحد أقصى [max] preset. */
fun upsertPreset(list: List<CustomPreset>, p: CustomPreset, max: Int = 12): List<CustomPreset> {
    val name = cleanPresetName(p.name)
    if (name.isEmpty()) return list
    val idx = list.indexOfFirst { it.name.equals(name, ignoreCase = true) }
    val item = p.copy(name = name)
    return when {
        idx >= 0 -> list.toMutableList().also { it[idx] = item }
        list.size >= max -> list
        else -> list + item
    }
}

/**
 * يعدّي مستويات preset اتحفظ على جهاز عدد باندات مختلف (مثلًا 5 -> 10) بالـ interpolation الخطي، عشان الـ preset يفضل
 * يطلع بنفس الشكل التقريبي. نفس العدد = نفس القيم.
 */
fun resampleLevels(levels: List<Int>, n: Int): List<Int> {
    if (n <= 0 || levels.isEmpty()) return emptyList()
    if (levels.size == n) return levels
    if (levels.size == 1) return List(n) { levels[0] }
    return List(n) { b ->
        val pos = if (n == 1) 0f else b.toFloat() / (n - 1) * (levels.size - 1)
        val lo = pos.toInt().coerceIn(0, levels.size - 1)
        val hi = (lo + 1).coerceAtMost(levels.size - 1)
        (levels[lo] + (levels[hi] - levels[lo]) * (pos - lo)).roundToInt()
    }
}

/** مفاتيح ربط الخرج: "b:BASS" لـ preset جاهز، "c:Name" لمخصّص. */
fun builtinKey(name: String) = "b:$name"
fun customKey(name: String) = "c:$name"

/** "OutputKind:key" سطر لكل خرج. */
fun encodeOutputAssign(m: Map<OutputKind, String>): String =
    m.entries.filter { '\n' !in it.value }.joinToString("\n") { "${it.key.name}\t${it.value}" }

fun decodeOutputAssign(s: String?): Map<OutputKind, String> {
    val out = LinkedHashMap<OutputKind, String>()
    for (line in s.orEmpty().lineSequence()) {
        val i = line.indexOf('\t')
        if (i <= 0) continue
        val k = outputKindOf(line.substring(0, i)) ?: continue
        val v = line.substring(i + 1)
        if (v.length > 2 && v[1] == ':') out[k] = v
    }
    return out
}
