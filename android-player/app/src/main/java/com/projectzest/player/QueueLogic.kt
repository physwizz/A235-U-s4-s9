package com.projectzest.player

import androidx.media3.common.Player

/*
 * دوال pure (من غير Android) عشان تتختبر بـ JUnit عادي.
 * الطابور نفسه والـ shuffle والـ repeat بقوا جوّه ExoPlayer (Media3)، فمفيش هنا nextIndex/prevIndex تاني.
 */

/**
 * تطبيع النص للبحث (عربي + إنجليزي): حروف صغيرة، وبيتجاهل التشكيل والتطويل،
 * ويوحّد أإآٱ -> ا، ى -> ي، ة -> ه، والأرقام العربية/الفارسية -> 0-9.
 * النص من غير أي حرف عربي (النطاق 0600-06FF) بيتحوّل لحروف صغيرة بس من غير بناء نص جديد (أسرع للمكتبات الكبيرة).
 */
fun normalizeSearch(s: String): String {
    if (s.none { it in '؀'..'ۿ' }) return s.lowercase()
    val sb = StringBuilder(s.length)
    for (ch in s) {
        when {
            ch in 'ً'..'ٟ' || ch == 'ٰ' || ch == 'ـ' -> {}   // تشكيل + ألف خنجرية + تطويل
            ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ' -> sb.append('ا')   // أ إ آ ٱ -> ا
            ch == 'ى' -> sb.append('ي')   // ى -> ي
            ch == 'ة' -> sb.append('ه')   // ة -> ه
            ch in '٠'..'٩' -> sb.append('0' + (ch - '٠'))   // ٠-٩
            ch in '۰'..'۹' -> sb.append('0' + (ch - '۰'))   // ۰-۹
            else -> sb.append(ch.lowercaseChar())
        }
    }
    return sb.toString()
}

/** بحث بسيط: فاضي = الكل، غير كده أي حقل فيه النص (من غير حساسية لحالة الحروف، وبيتجاهل التشكيل والهمزات في العربي). */
fun matches(query: String, vararg fields: String): Boolean {
    val q = normalizeSearch(query.trim())
    return q.isEmpty() || fields.any { normalizeSearch(it).contains(q) }
}

fun encodeIds(ids: List<Long>): String = ids.joinToString(",")

fun decodeIds(s: String?): List<Long> = s.orEmpty().split(",").mapNotNull { it.trim().toLongOrNull() }

/** حالة "كمّل من حيث وقفت": مكان الأغنية والوقت والـ shuffle والـ repeat (بنفس أرقام Player.REPEAT_MODE_*). */
data class ResumeMeta(val index: Int, val positionMs: Long, val shuffle: Boolean, val repeat: Int)

fun encodeMeta(m: ResumeMeta): String = "${m.index};${m.positionMs};${if (m.shuffle) 1 else 0};${m.repeat}"

fun decodeMeta(s: String?): ResumeMeta? {
    val p = s?.split(";") ?: return null
    if (p.size != 4) return null
    val index = p[0].toIntOrNull() ?: return null
    val pos = p[1].toLongOrNull() ?: return null
    val repeat = p[3].toIntOrNull() ?: return null
    return ResumeMeta(index, pos.coerceAtLeast(0), p[2] == "1", repeat)
}

/**
 * بعد ما نشيل الأغاني اللي اتمسحت من الجهاز (مش في [alive])، الأغنية الحالية مكانها الجديد إيه؟
 * null = الأغنية الحالية نفسها اتمسحت.
 */
fun remapIndex(ids: List<Long>, index: Int, alive: Set<Long>): Int? {
    val cur = ids.getOrNull(index) ?: return null
    if (cur !in alive) return null
    return ids.take(index).count { it in alive }
}

/** لو أغنية بايظة: نقفز للي بعدها، بس ماندورش على نفسنا للأبد لو الطابور كله بايظ. */
fun shouldSkipAfterError(errorStreak: Int, queueSize: Int): Boolean = queueSize > 1 && errorStreak < queueSize

/** "/storage/emulated/0/Music/Rock/a.mp3" -> "/storage/emulated/0/Music/Rock" */
fun folderOf(path: String?): String = path.orEmpty().substringBeforeLast('/', "")

/** اسم المجلد للعرض (آخر جزء من المسار). */
fun folderName(folder: String): String = folder.substringAfterLast('/').ifBlank { "/" }

/** يغيّر اسم مفتاح مع الحفاظ على الترتيب. null = اسم فاضي، أو القديم مش موجود، أو الجديد موجود قبل كده. */
fun <V> renameKey(m: Map<String, V>, old: String, new: String): Map<String, V>? {
    if (new.isBlank() || old !in m) return null
    if (new == old) return m
    if (new in m) return null
    val out = LinkedHashMap<String, V>()
    m.forEach { (k, v) -> out[if (k == old) new else k] = v }
    return out
}

/** أكتر الأغاني تشغيلًا (الأعلى عدّادًا أولًا، ولو اتساووا بالأقدم id). اللي عدّادها صفر مش بتظهر. */
fun topIds(counts: Map<Long, Int>, n: Int): List<Long> =
    counts.entries.filter { it.value > 0 }
        .sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
        .take(n).map { it.key }

fun encodeLevels(levels: List<Int>): String = levels.joinToString(",")

fun decodeLevels(s: String?): List<Int> = s.orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }

/** 1.0 -> "1.0x"، 1.25 -> "1.25x"، 0.75 -> "0.75x" */
fun speedLabel(speed: Float): String {
    val s = Math.round(speed * 100)
    val frac = (s % 100).toString().padStart(2, '0').trimEnd('0').ifEmpty { "0" }
    return "${s / 100}.${frac}x"
}

/** 60 -> "60 Hz"، 3600 -> "3.6 kHz"، 14000 -> "14 kHz" */
fun hzLabel(hz: Int): String {
    if (hz < 1000) return "$hz Hz"
    val k = hz / 1000
    val d = (hz % 1000) / 100
    return if (d == 0) "$k kHz" else "$k.$d kHz"
}

/** مستوى الباند بالـ millibel -> "+3.5 dB" */
fun dbLabel(mb: Int): String {
    val sign = if (mb > 0) "+" else if (mb < 0) "-" else ""
    val a = Math.abs(mb)
    return "$sign${a / 100}.${(a % 100) / 10} dB"
}

/**
 * Play next مع الـ shuffle: ExoPlayer بيحط الأغنية الجديدة في مكان عشوائي من ترتيب الـ shuffle.
 * [order] = مواضع الطابور بترتيب التشغيل الحالي. بنحرّك [item] لتبقى بعد [anchor] (الأغنية الحالية) على طول.
 * لو [item] أو [anchor] مش في الترتيب (أو هما نفس الموضع) بنرجّع نسخة من الترتيب زي ما هو،
 * لأن طول الترتيب لازم يفضل مساوي لطول الطابور.
 */
fun shuffleOrderWithNextAfter(order: IntArray, item: Int, anchor: Int): IntArray {
    if (item == anchor || item !in order || anchor !in order) return order.copyOf()
    val rest = order.filter { it != item }
    val at = rest.indexOf(anchor)
    return (rest.take(at + 1) + item + rest.drop(at + 1)).toIntArray()
}

/** "شغّال" بالنسبة للـ widget والـ tile: عايز يشغّل، ومش واقف ولا خلّص. (مصدر واحد للاتنين عشان ميختلفوش.) */
fun uiPlaying(playWhenReady: Boolean, playbackState: Int): Boolean =
    playWhenReady && playbackState != Player.STATE_ENDED && playbackState != Player.STATE_IDLE

/** Add to queue مع الـ shuffle: بنحرّك [item] لآخر ترتيب التشغيل عشان تتشغّل بعد كل اللي في الطابور (مش في مكان عشوائي). */
fun shuffleOrderWithItemLast(order: IntArray, item: Int): IntArray {
    if (item !in order) return order.copyOf()
    return (order.filter { it != item } + item).toIntArray()
}

/** نص المشاركة: "العنوان – الفنان" (الفنان بيتشال لو فاضي). */
fun shareText(title: String, artist: String): String =
    listOf(title, artist).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" – ")

/**
 * مفاتيح ثابتة لصفوف الطابور (للـ LazyColumn): id الأغنية + رقم التكرار،
 * لأن نفس الأغنية ممكن تتضاف أكتر من مرة. الصف بيحتفظ بمفتاحه وهو بيتسحب لمكان تاني.
 */
fun queueKeys(ids: List<Long>): List<String> {
    val seen = HashMap<Long, Int>()
    return ids.map { id ->
        val n = (seen[id] ?: 0) + 1
        seen[id] = n
        "$id#$n"
    }
}

/** ينقل العنصر من [from] لـ [to] (نفس معنى Player.moveMediaItem). مواضع غلط أو متساوية = نفس القايمة. */
fun <T> reorderList(list: List<T>, from: Int, to: Int): List<T> {
    if (from !in list.indices || to !in list.indices || from == to) return list
    val m = list.toMutableList()
    m.add(to, m.removeAt(from))
    return m
}

/**
 * "Play next" بالسحب على أغنية في الطابور: موضعها الجديد (بعد النقل) لتبقى بعد الأغنية الحالية على طول.
 * null = مفيش حاجة تتنقل (هي الحالية، أو هي أصلًا الجاية، أو مفيش أغنية حالية).
 */
fun playNextMoveTarget(from: Int, current: Int): Int? {
    if (current < 0 || from < 0 || from == current) return null
    val to = if (from < current) current else current + 1
    return if (to == from) null else to
}

/** أمان للإدراج بعد الـ Undo: لو الطابور اتغيّر، الموضع المحفوظ بيتقصّ على حدود الطابور الحالي. */
fun clampInsertIndex(index: Int, size: Int): Int = index.coerceIn(0, size.coerceAtLeast(0))

/** وقت السماع المطلوب عشان الأغنية تتعدّ: 30 ثانية، أو نص المدة لو الأغنية أقصر من دقيقة. */
fun countThresholdMs(durationMs: Long): Long =
    if (durationMs <= 0L) 30_000L else minOf(30_000L, durationMs / 2).coerceAtLeast(1_000L)
