package com.projectzest.launcher

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * منطق صافي (من غير Android) عشان يتجرب بـ unit tests: البحث، حفظ القوائم، النِّسَب، وتنسيق الوقت.
 */

/** تطبيق واحد في القايمة. [key] = ComponentName.flattenToString() (يعني pkg/activity). */
data class AppEntry(val key: String, val pkg: String, val label: String)

/** عربي لو لغة الجهاز عربي، وإلا إنجليزي. */
fun tr(ar: String, en: String): String = if (Locale.getDefault().language == "ar") ar else en

private val MARKS = Regex("[\u064B-\u0652\u0640]") // التشكيل والتطويل

private fun norm(s: String) = s.trim().lowercase(Locale.ROOT).replace(MARKS, "")
    .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')

/**
 * بحث التطبيقات: اللي اسمه بيبدأ بالكلمة الأول، بعدين اللي فيه كلمة بتبدأ بيها، بعدين اللي فيه الكلمة، وآخر حاجة اسم الـ package.
 * الترتيب جوه كل مجموعة بيفضل أبجدي (sortedBy ثابت).
 */
fun filterApps(apps: List<AppEntry>, query: String, uses: Map<String, Int> = emptyMap()): List<AppEntry> {
    val q = norm(query)
    if (q.isEmpty()) return apps
    return apps.mapNotNull { a ->
        val l = norm(a.label)
        val score = when {
            l.startsWith(q) -> 0
            l.split(' ').any { it.startsWith(q) } -> 1
            q.length >= 2 && initials(a.label).startsWith(q) -> 2
            l.contains(q) -> 3
            a.pkg.lowercase(Locale.ROOT).contains(q) -> 4
            else -> -1
        }
        if (score < 0) null else score to a
    }.sortedWith(compareBy<Pair<Int, AppEntry>> { it.first }.thenByDescending { uses[it.second.key] ?: 0 }).map { it.second }
}

/** أوائل الكلمات: "Google Maps" و"YouTube Music" و"GoogleMaps" بيدّوا gm / ym / gm (بعد التطبيع). */
fun initials(label: String): String {
    val sb = StringBuilder()
    var prev = ' '
    for (c in label) {
        if (c.isLetterOrDigit() && (!prev.isLetterOrDigit() || (prev.isLowerCase() && c.isUpperCase()))) sb.append(c)
        prev = c
    }
    return norm(sb.toString())
}

fun encodeList(l: List<String>): String = l.joinToString("\n")

fun decodeList(s: String?): List<String> = s.orEmpty().split('\n').filter { it.isNotBlank() }

/** يضيف العنصر لو مش موجود (ولسه فيه مكان)، ويشيله لو موجود. */
fun toggled(list: List<String>, item: String, max: Int = Int.MAX_VALUE): List<String> = when {
    item in list -> list - item
    list.size >= max -> list
    else -> list + item
}

/** نسبة بين 0 و 1 (آمنة لو الإجمالي صفر). */
fun fraction(part: Long, total: Long): Float = if (total <= 0L) 0f else (part.toFloat() / total).coerceIn(0f, 1f)

fun formatTime(ms: Long, is24: Boolean, locale: Locale = Locale.getDefault()): String =
    SimpleDateFormat(if (is24) "HH:mm" else "h:mm", locale).format(Date(ms))

fun formatDate(ms: Long, locale: Locale = Locale.getDefault()): String =
    SimpleDateFormat("EEEE d MMMM", locale).format(Date(ms))

const val RECENT_MAX = 8

/** يحط التطبيق في أول قايمة "الأخيرة" (من غير تكرار) ويقصّها على [max]. */
fun pushRecent(list: List<String>, key: String, max: Int = RECENT_MAX): List<String> =
    (listOf(key) + list.filter { it != key }).take(max)

/** الحرف اللي التطبيق بيتحط تحته في شريط الحروف ("#" لو مش حرف). */
fun sectionLetter(label: String): String {
    var c = label.trim().firstOrNull() ?: return "#"
    if (c in "أإآ") c = 'ا'
    return if (c.isLetter()) c.uppercaseChar().toString() else "#"
}

/** أول مكان لكل حرف في القايمة المرتبة، بترتيب ظهورهم: [("A", 0), ("C", 3), ...] */
fun letterIndexes(apps: List<AppEntry>): List<Pair<String, Int>> {
    val out = ArrayList<Pair<String, Int>>()
    val seen = HashSet<String>()
    apps.forEachIndexed { i, a ->
        val l = sectionLetter(a.label)
        if (seen.add(l)) out.add(l to i)
    }
    return out
}

/** يبدّل العنصر مع أقرب جار ظاهر (delta = -1 أو 1). */
fun moved(list: List<String>, item: String, delta: Int, present: (String) -> Boolean): List<String> {
    val i = list.indexOf(item)
    if (i < 0) return list
    var j = i + delta
    while (j in list.indices && !present(list[j])) j += delta
    if (j !in list.indices) return list
    return list.toMutableList().also { it[i] = list[j]; it[j] = item }
}

data class Folder(val name: String, val keys: List<String>)

/** سطر لكل فولدر: الاسم وبعده المفاتيح، مفصولين بـ tab. */
fun encodeFolders(l: List<Folder>): String = l.joinToString("\n") { (listOf(it.name) + it.keys).joinToString("\t") }

fun decodeFolders(s: String?): List<Folder> = decodeList(s).mapNotNull { line ->
    val p = line.split('\t')
    if (p.size < 2) null else Folder(p[0], p.drop(1))
}

/** يشيل المفاتيح من كل الفولدرات، والفولدر الفاضي بيتمسح. */
fun removeFromFolders(l: List<Folder>, match: (String) -> Boolean): List<Folder> =
    l.map { f -> f.copy(keys = f.keys.filterNot(match)) }.filter { it.keys.isNotEmpty() }

/** الاسم بعد التنضيف (من غير tab أو سطر جديد، ولحد ٢٠ حرف). */
fun cleanFolderName(name: String): String = name.replace('\t', ' ').replace('\n', ' ').trim().take(20)

/** يغير اسم فولدر. null لو الاسم فاضي أو مستخدم لفولدر تاني. */
fun renameInFolders(l: List<Folder>, old: String, new: String): List<Folder>? {
    val n = cleanFolderName(new)
    if (n.isEmpty() || (n != old && l.any { it.name == n })) return null
    return l.map { if (it.name == old) it.copy(name = n) else it }
}

/** التطبيق بيبقى في فولدر واحد بس. */
fun addToFolder(l: List<Folder>, name: String, key: String): List<Folder> {
    val n = cleanFolderName(name)
    if (n.isEmpty()) return l
    val rest = removeFromFolders(l) { it == key }
    return if (rest.any { it.name == n }) rest.map { if (it.name == n) it.copy(keys = it.keys + key) else it }
    else rest + Folder(n, listOf(key))
}

fun encodeUses(m: Map<String, Int>): String = m.entries.joinToString("\n") { "${it.key}\t${it.value}" }

fun decodeUses(s: String?): Map<String, Int> = decodeList(s).mapNotNull { line ->
    val p = line.split('\t')
    val n = p.getOrNull(1)?.toIntOrNull()
    if (n == null) null else p[0] to n
}.toMap()

/** آلة حاسبة بسيطة (+ - * / وأقواس). بترجع null لو النص مش عملية حسابية. */
fun calc(input: String): String? {
    if (input.length > 60) return null
    val s = input.map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")
        .replace('×', '*').replace('÷', '/').replace('٫', '.').replace(" ", "")
    if (s.drop(1).none { it in "+-*/" }) return null
    var i = 0
    fun eat(c: Char) = if (i < s.length && s[i] == c) { i++; true } else false
    fun expr(): Double {
        fun factor(): Double {
            if (eat('-')) return -factor()
            if (eat('(')) { val v = expr(); require(eat(')')); return v }
            val start = i
            while (i < s.length && (s[i] in '0'..'9' || s[i] == '.')) i++
            return s.substring(start, i).toDouble()
        }
        fun term(): Double {
            var v = factor()
            while (true) v = if (eat('*')) v * factor() else if (eat('/')) v / factor() else return v
        }
        var v = term()
        while (true) v = if (eat('+')) v + term() else if (eat('-')) v - term() else return v
    }
    val v = runCatching { expr().also { require(i == s.length) } }.getOrNull() ?: return null
    if (v.isNaN() || v.isInfinite()) return null
    return java.math.BigDecimal(v).round(java.math.MathContext(12)).stripTrailingZeros().toPlainString()
}

data class SysSetting(val ar: String, val en: String, val action: String)

val SYS_SETTINGS = listOf(
    SysSetting("الواي فاي", "Wi-Fi", "android.settings.WIFI_SETTINGS"),
    SysSetting("البلوتوث", "Bluetooth", "android.settings.BLUETOOTH_SETTINGS"),
    SysSetting("الشاشة والسطوع", "Display", "android.settings.DISPLAY_SETTINGS"),
    SysSetting("الصوت", "Sound", "android.settings.SOUND_SETTINGS"),
    SysSetting("البطارية", "Battery saver", "android.settings.BATTERY_SAVER_SETTINGS"),
    SysSetting("التخزين", "Storage", "android.settings.INTERNAL_STORAGE_SETTINGS"),
    SysSetting("التطبيقات", "Apps", "android.settings.APPLICATION_SETTINGS"),
    SysSetting("الموقع", "Location", "android.settings.LOCATION_SOURCE_SETTINGS"),
    SysSetting("التاريخ والوقت", "Date and time", "android.settings.DATE_SETTINGS"),
)

fun findSettings(query: String): List<SysSetting> {
    val q = norm(query)
    if (q.length < 2) return emptyList()
    return SYS_SETTINGS.filter { norm(it.ar).contains(q) || norm(it.en).contains(q) }.take(3)
}

/** هل الساعة [h] جوه الفترة؟ بتدعم الفترة اللي بتعدي نص الليل. */
fun inHours(h: Int, from: Int, to: Int): Boolean = if (from <= to) h >= from && h < to else h >= from || h < to

fun isPhoneNumber(q: String): Boolean = Regex("\\+?[0-9٠-٩ ]{5,16}").matches(q.trim())

fun isWebAddress(q: String): Boolean = Regex("(https?://)?([A-Za-z0-9-]+\\.)+[A-Za-z]{2,}(/\\S*)?").matches(q.trim())

/**
 * وقت الشاشة النهاردة: [usage] = package -> مللي ثانية. الإجمالي لتطبيقات [counted] بس،
 * وأكتر تطبيق من [topAllowed] (يعني من غير المخفي والنظام). بيرجّع (الإجمالي، package أو null).
 */
fun screenTime(usage: Map<String, Long>, counted: Set<String>, topAllowed: Set<String>): Pair<Long, String?> {
    val total = usage.filterKeys { it in counted }.values.sum()
    val top = usage.filterKeys { it in topAllowed }.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
    return total to top
}

fun formatDuration(ms: Long, hUnit: String, mUnit: String): String {
    val min = (ms.coerceAtLeast(0) / 60_000).toInt()
    return if (min >= 60) "${min / 60}$hUnit ${min % 60}$mUnit" else "$min$mUnit"
}

// ---------- محوّل الوحدات: "5km to mi" / "100 c to f" / "1 kg lb" ----------

private class U(val name: String, val dim: String, val f: Double)

private val UNITS: Map<String, U> = buildMap {
    fun add(dim: String, name: String, f: Double, vararg aliases: String) { (aliases.toList() + name.lowercase()).forEach { put(it, U(name, dim, f)) } }
    add("len", "mm", 0.001); add("len", "cm", 0.01); add("len", "m", 1.0, "meter", "meters"); add("len", "km", 1000.0)
    add("len", "in", 0.0254, "inch", "inches"); add("len", "ft", 0.3048, "foot", "feet"); add("len", "yd", 0.9144)
    add("len", "mi", 1609.344, "mile", "miles")
    add("mass", "g", 0.001); add("mass", "kg", 1.0); add("mass", "lb", 0.45359237, "lbs", "pound", "pounds"); add("mass", "oz", 0.028349523125)
    add("vol", "ml", 0.001); add("vol", "l", 1.0, "liter", "liters"); add("vol", "gal", 3.785411784, "gallon", "gallons")
    add("temp", "°C", 0.0, "c", "celsius"); add("temp", "°F", 0.0, "f", "fahrenheit"); add("temp", "K", 0.0, "k", "kelvin")
}

private val CONVERT = Regex("""(-?\d+(?:\.\d+)?)\s*([a-z°]+)\s*(?:to|in|=|->|>)?\s*([a-z°]+)""")

private fun fmtNum(v: Double): String = java.math.BigDecimal(v).round(java.math.MathContext(6)).stripTrailingZeros().toPlainString()

/** بيرجّع الناتج بالوحدة ("3.10686 mi")، أو null لو النص مش تحويل صالح (أو الوحدات من نوعين مختلفين). */
fun convertUnits(input: String): String? {
    if (input.length > 40) return null
    val s = input.trim().lowercase(Locale.ROOT).map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("").replace('٫', '.')
    val m = CONVERT.matchEntire(s) ?: return null
    val v = m.groupValues[1].toDoubleOrNull() ?: return null
    val from = UNITS[m.groupValues[2].replace("°", "")] ?: return null
    val to = UNITS[m.groupValues[3].replace("°", "")] ?: return null
    if (from.dim != to.dim) return null
    val out = if (from.dim == "temp") {
        val c = when (from.name) { "°F" -> (v - 32) * 5 / 9; "K" -> v - 273.15; else -> v }
        when (to.name) { "°F" -> c * 9 / 5 + 32; "K" -> c + 273.15; else -> c }
    } else v * from.f / to.f
    if (out.isNaN() || out.isInfinite()) return null
    return fmtNum(out) + " " + to.name
}

// ---------- أفعال سريعة في البحث: "timer 5" / "مؤقت 10 د" / "torch" ----------

sealed interface Quick {
    data class Timer(val seconds: Int) : Quick
    object Torch : Quick
}

private val TIMER = Regex("""(timer|مؤقت|تايمر)\s+(\d{1,4})\s*(s|sec|ث|m|min|د|h|س)?""")

fun parseQuick(input: String): Quick? {
    val q = input.trim().lowercase(Locale.ROOT).map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")
    if (q in setOf("torch", "flashlight", "كشاف", "فلاش")) return Quick.Torch
    val m = TIMER.matchEntire(q) ?: return null
    val n = m.groupValues[2].toInt()
    val secs = when (m.groupValues[3]) { "s", "sec", "ث" -> n; "h", "س" -> n * 3600; else -> n * 60 }
    return if (secs in 1..86_400) Quick.Timer(secs) else null
}

fun timerLabel(secs: Int, h: String, m: String, s: String): String =
    if (secs < 60 || secs % 60 != 0) "$secs$s" else formatDuration(secs * 1000L, h, m)

// ---------- تنضيف بيانات تطبيق اتشال (المفاتيح بالشكل pkg/activity) ----------

fun List<String>.withoutPackage(pkg: String): List<String> = filterNot { it.startsWith("$pkg/") }

fun <V> Map<String, V>.withoutPackage(pkg: String): Map<String, V> = filterKeys { !it.startsWith("$pkg/") }

/** نص عدّاد الإشعارات: null لو واحد أو أقل (بنعرض نقطة بس)، و"99+" لو أكتر. */
fun badgeText(n: Int): String? = when { n <= 1 -> null; n > 99 -> "99+"; else -> n.toString() }

// ---------- اختصارات التطبيقات المثبّتة في الرئيسية ----------

data class Pin(val pkg: String, val id: String, val label: String)

private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')

fun encodePins(l: List<Pin>): String = l.joinToString("\n") { listOf(it.pkg, it.id, it.label).joinToString("\t") { f -> clean(f) } }

fun decodePins(s: String?): List<Pin> = decodeList(s).mapNotNull { line ->
    val p = line.split('\t', limit = 3)
    if (p.size == 3 && p[0].isNotBlank() && p[1].isNotBlank()) Pin(p[0], p[1], p[2]) else null
}

const val PINS_MAX = 8

/** يثبّت الاختصار لو مش موجود (ولسه فيه مكان)، ويشيله لو موجود. */
fun toggledPin(l: List<Pin>, pin: Pin, max: Int = PINS_MAX): List<Pin> = when {
    l.any { it.pkg == pin.pkg && it.id == pin.id } -> l.filterNot { it.pkg == pin.pkg && it.id == pin.id }
    l.size >= max -> l
    else -> l + pin
}

fun pinsWithout(l: List<Pin>, pkg: String): List<Pin> = l.filterNot { it.pkg == pkg }

// ---------- نسخ تلقائية للإعدادات (تتحفظ جوه التطبيق، آخر ٣ بس) ----------

const val SNAP_KEEP = 3
const val SNAP_DAYS = 7L

fun snapshotName(ms: Long): String =
    "zest-launcher-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(ms)) + ".json"

fun isSnapshot(name: String): Boolean = name.startsWith("zest-launcher-") && name.endsWith(".json")

/** الملفات اللي تتمسح: كل النسخ ما عدا أحدث [keep] (الاسم بيترتب بالتاريخ). */
fun snapshotsToDelete(names: List<String>, keep: Int = SNAP_KEEP): List<String> =
    names.filter { isSnapshot(it) }.sortedDescending().drop(keep)

fun snapshotDue(lastMs: Long, now: Long, days: Long = SNAP_DAYS): Boolean = lastMs <= 0L || now - lastMs >= days * 86_400_000L

// ---------- إيماءات بصباعين ----------
const val G_NONE = 0
const val G_SEARCH = 1
const val G_SHADE = 2
const val G_LOCK = 3
const val G_SETTINGS = 4

/** سحب بصباعين: -1 لفوق، 1 لتحت، 0 لو الحركة أقل من الحد. [startY]/[endY] متوسط مكان الصباعين. */
fun twoFingerSwipe(startY: Float, endY: Float, threshold: Float): Int {
    val d = endY - startY
    return when {
        d <= -threshold -> -1
        d >= threshold -> 1
        else -> 0
    }
}
