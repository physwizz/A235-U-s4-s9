package com.projectzest.player

import java.text.Collator
import java.util.Locale

/*
 * دوال pure (من غير Android) للمجلدات المستبعدة، تثبيت القوائم بالمسار، وM3U.
 */

// ───────── المجلدات المستبعدة ─────────

/** المجلد نفسه أو أي مجلد جواه. */
fun isExcluded(folder: String, excluded: Set<String>): Boolean =
    excluded.any { folder == it || folder.startsWith("$it/") }

fun encodeFolders(s: Set<String>): String = s.filter { it.isNotBlank() && '\n' !in it }.sorted().joinToString("\n")

fun decodeFolders(s: String?): Set<String> = s.orEmpty().split("\n").filter { it.isNotBlank() }.toSet()

// ───────── فلتر المكتبة (IS_MUSIC / كل الصوتيات) ─────────

/**
 * شرط الـ SQL لتحميل المكتبة. الوضع العادي: IS_MUSIC فقط (بيخبّي البودكاست والكتب الصوتية).
 * وضع [allAudio]: كل الصوتيات ما عدا النغمات والمنبّهات وأصوات الإشعارات.
 * (أسماء الأعمدة نصوص ثابتة هنا عشان الدالة تفضل pure وتتختبر على JVM؛ هي نفس MediaStore.Audio.Media.*)
 */
fun audioSelection(allAudio: Boolean, minDurationMs: Long): String {
    val kind = if (allAudio) {
        "(is_ringtone IS NULL OR is_ringtone = 0) AND (is_alarm IS NULL OR is_alarm = 0) AND (is_notification IS NULL OR is_notification = 0)"
    } else {
        "is_music != 0"
    }
    return "$kind AND duration > $minDurationMs"
}

// ───────── ثبات القوائم (MediaStore._ID ممكن يتغيّر بعد إعادة الفحص) ─────────

/** "id<TAB>path" سطر لكل أغنية. المسارات اللي فيها سطر جديد أو tab بتتجاهل. */
fun encodePaths(m: Map<Long, String>): String =
    m.entries.filter { '\n' !in it.value && '\t' !in it.value }.joinToString("\n") { "${it.key}\t${it.value}" }

fun decodePaths(s: String?): Map<Long, String> {
    val out = LinkedHashMap<Long, String>()
    for (line in s.orEmpty().lineSequence()) {
        val i = line.indexOf('\t')
        if (i <= 0) continue
        val id = line.substring(0, i).toLongOrNull() ?: continue
        val p = line.substring(i + 1)
        if (p.isNotEmpty()) out[id] = p
    }
    return out
}

/**
 * يصلّح الـ ids المحفوظة بعد ما MediaStore يغيّرها.
 * [stored] = المسار اللي اتسجّل لكل id، [idToPath]/[pathToId] = المكتبة الحالية.
 * لو الـ id مش موجود أو بقى على مسار تاني، ندوّر على المسار القديم، ولو ملقيناهوش نسيب الـ id زي ما هو.
 */
fun reconcileIds(ids: List<Long>, stored: Map<Long, String>, idToPath: Map<Long, String>, pathToId: Map<String, Long>): List<Long> =
    ids.map { id ->
        val old = stored[id]
        if (old != null && idToPath[id] != old) pathToId[old] ?: id else id
    }.distinct()

// ───────── M3U ─────────

/** الحقول اللي محتاجها M3U بس (عشان الدوال تفضل pure). */
data class M3uTrack(val id: Long, val path: String, val title: String, val artist: String, val durationMs: Long)

data class M3uEntry(val path: String, val title: String = "")

private fun oneLine(s: String): String = s.replace(Regex("[\r\n]+"), " ").trim()

fun buildM3u(tracks: List<M3uTrack>): String {
    val sb = StringBuilder("#EXTM3U\n")
    for (t in tracks) {
        if (t.path.isBlank()) continue
        sb.append("#EXTINF:").append(t.durationMs / 1000).append(',')
            .append(oneLine(t.artist)).append(" - ").append(oneLine(t.title)).append('\n')
        sb.append(t.path).append('\n')
    }
    return sb.toString()
}

fun parseM3u(text: String): List<M3uEntry> {
    val out = ArrayList<M3uEntry>()
    var title = ""
    for (raw in text.removePrefix("\uFEFF").lineSequence()) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        if (line.startsWith("#")) {
            if (line.startsWith("#EXTINF:", ignoreCase = true)) title = line.substringAfter(',', "").trim()
            continue
        }
        out += M3uEntry(line.replace('\\', '/'), title)
        title = ""
    }
    return out
}

fun fileNameOf(path: String): String = path.replace('\\', '/').substringAfterLast('/')

/**
 * يطابق مدخلات M3U مع المكتبة: المسار الكامل أولًا، بعدين اسم الملف (لو مش مكرر)، بعدين "الفنان - العنوان".
 * بيرجّع الـ ids بالترتيب (من غير تكرار) وعدد اللي ملقيناهوش.
 */
fun matchM3u(entries: List<M3uEntry>, tracks: List<M3uTrack>): Pair<List<Long>, Int> {
    val byPath = HashMap<String, Long>()
    val byName = HashMap<String, MutableList<Long>>()
    val byTitle = HashMap<String, MutableList<Long>>()
    for (t in tracks) {
        if (t.path.isNotBlank()) {
            byPath[t.path.lowercase()] = t.id
            byName.getOrPut(fileNameOf(t.path).lowercase()) { ArrayList() } += t.id
        }
        byTitle.getOrPut("${oneLine(t.artist)} - ${oneLine(t.title)}".lowercase()) { ArrayList() } += t.id
    }
    val ids = LinkedHashSet<Long>()
    var missed = 0
    for (e in entries) {
        val id = byPath[e.path.lowercase()]
            ?: byName[fileNameOf(e.path).lowercase()]?.singleOrNull()
            ?: e.title.takeIf { it.isNotBlank() }?.let { byTitle[it.lowercase()]?.singleOrNull() }
        if (id != null) ids += id else missed++
    }
    return ids.toList() to missed
}

/** اسم ملف آمن للتصدير. */
fun safeFileName(name: String): String =
    name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "playlist" }

// ───────── لون الغلاف ─────────

/**
 * اللون الغالب (الأكثر حيوية) من بكسلات ARGB صغيرة. بيتجاهل الداكن/الباهت/الشفاف.
 * null = غلاف رمادي أو من غير ألوان واضحة (نرجع لألوان Aurora العادية).
 */
fun dominantColor(pixels: IntArray): Int? {
    val w = DoubleArray(12)
    val sr = DoubleArray(12)
    val sg = DoubleArray(12)
    val sb = DoubleArray(12)
    for (p in pixels) {
        if (((p ushr 24) and 0xFF) < 128) continue
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        val mx = maxOf(r, g, b)
        val mn = minOf(r, g, b)
        if (mx == 0) continue
        val v = mx / 255.0
        val s = (mx - mn).toDouble() / mx
        if (v < 0.2 || s < 0.25) continue
        val d = (mx - mn).toDouble()
        var h = when (mx) {
            r -> ((g - b) / d) % 6
            g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        }
        if (h < 0) h += 6
        val k = (h * 2).toInt().coerceIn(0, 11)
        val wt = s * v
        w[k] += wt
        sr[k] += r * wt
        sg[k] += g * wt
        sb[k] += b * wt
    }
    var best = 0
    for (i in 1 until 12) if (w[i] > w[best]) best = i
    if (w[best] <= 0.0) return null
    val r = Math.round(sr[best] / w[best]).toInt().coerceIn(0, 255)
    val g = Math.round(sg[best] / w[best]).toInt().coerceIn(0, 255)
    val b = Math.round(sb[best] / w[best]).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

// ───────── ترتيب تاب Songs ─────────

/**
 * مقارنة أسماء حسب لغة الجهاز (Collator): الحروف العربية بترتيبها الأبجدي الصح، وبتتجاهل التشكيل
 * وفرق الهمزات (أ إ آ = ا) والحروف الكبيرة/الصغيرة، بدل `lowercase()` اللي بيرتّب بقيمة الـ Unicode.
 */
private val nameCollator: Collator by lazy {
    Collator.getInstance(Locale.getDefault()).apply {
        strength = Collator.PRIMARY
        decomposition = Collator.CANONICAL_DECOMPOSITION
    }
}

/** بنطبّع الأول بـ [normalizeSearch] (همزات/تشكيل/تطويل/حروف كبيرة) عشان الترتيب يطلع ثابت على أي جهاز. */
val nameComparator: Comparator<String> = Comparator { a, b -> nameCollator.compare(normalizeSearch(a), normalizeSearch(b)) }

enum class SongSort { TITLE, ARTIST, NEWEST, LONGEST }

fun songSortOf(name: String?): SongSort = SongSort.entries.firstOrNull { it.name == name } ?: SongSort.TITLE

/** نسخة عامة من غير Android عشان تتختبر على JVM. */
fun <T> sortItems(list: List<T>, sort: SongSort, title: (T) -> String, artist: (T) -> String, added: (T) -> Long, duration: (T) -> Long): List<T> = when (sort) {
    SongSort.TITLE -> list.sortedWith(compareBy(nameComparator) { title(it) })
    SongSort.ARTIST -> list.sortedWith(compareBy<T, String>(nameComparator) { artist(it) }.thenBy(nameComparator) { title(it) })
    SongSort.NEWEST -> list.sortedByDescending { added(it) }
    SongSort.LONGEST -> list.sortedByDescending { duration(it) }
}

fun sortTracks(list: List<Track>, sort: SongSort): List<Track> =
    sortItems(list, sort, { it.title }, { it.artist }, { it.addedAt }, { it.durationMs })

// ───────── ترتيب أغاني الألبوم ─────────

/**
 * ترتيب أغاني ألبوم برقم التراك. MediaStore.TRACK بيحط الديسك×1000 + التراك (1001, 1002, 2001...)
 * فالأقراص المتعددة بتترتب صح من غير حساب زيادة. الأغاني من غير رقم (0 أو أقل) في الآخر بالعنوان.
 * الترتيب ثابت (stable) فلو اتساووا بنفس الرقم والعنوان بيفضلوا زي ما كانوا.
 */
fun <T> albumOrder(list: List<T>, trackNo: (T) -> Int, title: (T) -> String): List<T> =
    list.sortedWith(
        compareBy<T> { trackNo(it).let { n -> if (n > 0) n else Int.MAX_VALUE } }.thenBy(nameComparator) { title(it) },
    )

fun sortAlbumTracks(list: List<Track>): List<Track> = albumOrder(list, { it.trackNo }, { it.title })

// ───────── الألبومات: ALBUM_ARTIST والسنة ─────────

/**
 * مفتاح تجميع الألبوم. لو الملف فيه ALBUM_ARTIST واسم ألبوم، بنجمّع بالاتنين (اسم الألبوم + فنان الألبوم)
 * فألبوم "Various Artists" مبيتفرّقش حسب فنان كل أغنية. من غيرهم بنرجع لـ albumId بتاع MediaStore.
 */
fun albumKeyOf(albumId: Long, album: String, albumArtist: String): String =
    if (albumArtist.isNotBlank() && album.isNotBlank()) "aa:${normName(album)}\u0001${normName(albumArtist)}" else "id:$albumId"

/** اسم الفنان المعروض للألبوم: ALBUM_ARTIST لو موجود، وإلا لو فيه أكتر من فنان [various]، وإلا الفنان الوحيد. */
fun albumArtistLabel(albumArtists: List<String>, artists: List<String>, various: String): String {
    albumArtists.firstOrNull { it.isNotBlank() }?.let { return it }
    val distinct = artists.filter { it.isNotBlank() }.map { normName(it) }.distinct()
    return if (distinct.size > 1) various else artists.firstOrNull { it.isNotBlank() }.orEmpty()
}

/** سنة الألبوم: أقدم سنة منطقية بين أغانيه، أو 0 لو مفيش. */
fun albumYear(years: List<Int>): Int = years.filter { it in 1000..2999 }.minOrNull() ?: 0

// ───────── ملخّص المكتبة ─────────

/** إجمالي مدة بصيغة قصيرة: "42m" أو "3h 05m" (من غير أيام عشان تفضل قصيرة). */
fun formatTotal(ms: Long): String {
    val min = (ms.coerceAtLeast(0) / 60_000)
    return if (min < 60) "${min}m" else "${min / 60}h ${(min % 60).toString().padStart(2, '0')}m"
}

/** السرعة بتتقرّب لأقرب 0.05 (سلايدر السرعة)، ومحصورة بين 0.5 و3. */
fun snapSpeed(v: Float): Float = (Math.round(v.coerceIn(0.5f, 3f) * 20) / 20f)

// ───────── "التالي" في شاشة التشغيل ─────────

/** index الأغنية الجاية، أو null لو مش معروفة (shuffle بيغيّر الترتيب) أو الطابور هيخلص. */
fun nextUpIndex(index: Int, size: Int, shuffle: Boolean, repeat: RepeatMode): Int? = when {
    shuffle || index !in 0 until size -> null
    repeat == RepeatMode.ONE -> null
    index + 1 < size -> index + 1
    repeat == RepeatMode.ALL && size > 1 -> 0
    else -> null
}

/** index الأغنية اللي قبل الحالية (لطرف الغلاف في الكاروسيل)، أو null لو مش معروفة أو مفيش. */
fun prevUpIndex(index: Int, size: Int, shuffle: Boolean, repeat: RepeatMode): Int? = when {
    shuffle || index !in 0 until size -> null
    repeat == RepeatMode.ONE -> null
    index > 0 -> index - 1
    repeat == RepeatMode.ALL && size > 1 -> size - 1
    else -> null
}

// ───────── المكرّرات + وقت الطابور + تفاصيل الأغنية ─────────

private fun normName(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

/**
 * أغاني مكرّرة = نفس العنوان والفنان (من غير حساسية لحالة الحروف والمسافات) ومدتها متقاربة (نفس نطاق الـ 2 ثانية).
 * الأغاني من غير عنوان بتتجاهل. بترجّع مجموعات فيها أغنيتين أو أكتر، مرتبة بالعنوان.
 */
fun <T> findDuplicateGroups(list: List<T>, title: (T) -> String, artist: (T) -> String, durationMs: (T) -> Long): List<List<T>> =
    list.filter { normName(title(it)).isNotEmpty() }
        .groupBy { Triple(normName(title(it)), normName(artist(it)), durationMs(it) / 2000) }
        .values.filter { it.size > 1 }
        .sortedBy { normName(title(it.first())) }

fun findDuplicateTracks(tracks: List<Track>): List<Track> =
    findDuplicateGroups(tracks, { it.title }, { it.artist }, { it.durationMs }).flatten()

/** الوقت المتبقي في الطابور: الباقي من الحالية + اللي بعدها. مع الـ shuffle الترتيب مجهول فبنرجّع إجمالي الطابور. */
fun queueTimeMs(durations: List<Long>, index: Int, positionMs: Long, shuffle: Boolean): Long {
    if (shuffle || index !in durations.indices) return durations.sum()
    return (durations[index] - positionMs).coerceAtLeast(0L) + durations.drop(index + 1).sum()
}

/** امتداد الملف بحروف كبيرة ("a/b/song.mp3" -> "MP3")، أو فاضي لو مفيش امتداد. */
fun fileExt(path: String): String {
    val name = path.substringAfterLast('/')
    return if ('.' in name) name.substringAfterLast('.').uppercase() else ""
}

// ───────── ترتيب الفنانين والألبومات ─────────

enum class GroupSort { NAME, COUNT }

fun groupSortOf(name: String?): GroupSort = GroupSort.entries.firstOrNull { it.name == name } ?: GroupSort.NAME

/** ترتيب مجموعات (فنان/ألبوم): بالاسم، أو الأكتر أغاني أولًا (ولو اتساووا بالاسم). */
fun <K, V> sortGroups(groups: List<Pair<K, List<V>>>, sort: GroupSort, name: (Pair<K, List<V>>) -> String): List<Pair<K, List<V>>> = when (sort) {
    GroupSort.NAME -> groups.sortedWith(compareBy(nameComparator) { name(it) })
    GroupSort.COUNT -> groups.sortedWith(compareByDescending<Pair<K, List<V>>> { it.second.size }.thenBy(nameComparator) { name(it) })
}


private val RECORDING_FOLDER = Regex(
    "(^|[ _-])(rec|recs|recorder|recordings?|voice[ _-]?(recorder|memos?|notes?)|call[ _-]?recordings?|sound[ _-]?recorder)($|[ _-])",
    RegexOption.IGNORE_CASE,
)

/** هل المجلد ده مجلد تسجيلات صوتية (مش موسيقى)؟ بنطابق على اسم آخر مجلد بس. */
fun isRecordingFolder(folder: String): Boolean = RECORDING_FOLDER.containsMatchIn(folderName(folder))

/** حرف القسم في شريط السحب السريع: بيوحّد الهمزات والتشكيل في العربي (أحمد/احمد -> ا) والحروف اللاتينية بتبقى كابيتال، وأي حاجة تانية "#". */
fun sectionLetter(s: String): String {
    val c = normalizeSearch(s.trim()).firstOrNull() ?: return "#"
    return if (c.isLetter()) c.uppercaseChar().toString() else "#"
}
