package com.projectzest.player

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** المفضّلة وقوائم التشغيل: بتتحفظ في SharedPreferences (أوفلاين بالكامل). */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("zest_player", Context.MODE_PRIVATE)

    var favorites: List<Long> by mutableStateOf(decodeIds(sp.getString("fav", null)))
        private set
    var playlists: Map<String, List<Long>> by mutableStateOf(loadPlaylists())
        private set

    /** id -> المسار وقت الحفظ. لو MediaStore غيّر الـ ids بعد إعادة الفحص بنرجّع القوائم بالمسار. */
    private var paths: Map<Long, String> = decodePaths(sp.getString("paths", null))
    /** id -> المسار في المكتبة الحالية (من آخر [sync]). */
    private var known: Map<Long, String> = emptyMap()

    // المفضّلة ممكن تتغيّر من الخدمة (زرار القلب في الإشعار): بنسمع على الـ prefs عشان الواجهة تتحدّث.
    private val favListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "fav") {
            val ids = decodeIds(sp.getString("fav", null))
            if (ids != favorites) { favorites = ids; ids.forEach { notePath(it) } }
        }
    }

    init { sp.registerOnSharedPreferenceChangeListener(favListener) }

    private fun savePaths() { sp.edit().putString("paths", encodePaths(paths)).apply() }

    private fun notePath(id: Long) {
        val p = known[id] ?: return
        if (paths[id] == p) return
        paths = paths + (id to p)
        savePaths()
    }

    /** يتنادى مع كل تحميل للمكتبة: يصلّح الـ ids اللي اتغيّرت ويسجّل مسارات المفضّلة والقوائم. */
    fun sync(tracks: List<Track>) {
        val idToPath = HashMap<Long, String>()
        val pathToId = HashMap<String, Long>()
        for (t in tracks) if (t.path.isNotBlank()) { idToPath[t.id] = t.path; pathToId[t.path] = t.id }
        known = idToPath
        val newFav = reconcileIds(favorites, paths, idToPath, pathToId)
        val newPl = LinkedHashMap<String, List<Long>>()
        playlists.forEach { (n, ids) -> newPl[n] = reconcileIds(ids, paths, idToPath, pathToId) }
        val used = LinkedHashSet<Long>(newFav)
        newPl.values.forEach { used += it }
        val newPaths = LinkedHashMap<Long, String>()
        for (id in used) (idToPath[id] ?: paths[id])?.let { newPaths[id] = it }
        if (newFav != favorites) { favorites = newFav; saveFav() }
        if (newPl != playlists) { playlists = newPl; savePlaylists() }
        if (newPaths != paths) { paths = newPaths; savePaths() }
    }

    /** استيراد قايمة جاهزة (من M3U). لو الاسم موجود بنزوّد (2) وهكذا. بيرجّع الاسم اللي اتحفظ بيه. */
    fun importPlaylist(name: String, ids: List<Long>): String {
        val base = cleanName(name).ifEmpty { "Playlist" }
        var n = base
        var i = 2
        while (n in playlists) {
            val sfx = " ($i)"
            n = base.take(40 - sfx.length) + sfx
            i++
        }
        playlists = playlists + (n to ids.distinct())
        ids.forEach { notePath(it) }
        savePlaylists()
        return n
    }

    /**
     * القوايم: فهرس الأسماء في [PL_INDEX] وكل قايمة في "plx_<الاسم>". الصيغة القديمة كانت "pl_names" + "pl_<الاسم>"،
     * وقايمة اسمها "names" كانت بتكتب فوق الفهرس وتضيّع كل القوايم، فبنقرا القديم مرة واحدة وننقله للمفاتيح الجديدة.
     */
    private fun loadPlaylists(): Map<String, List<Long>> {
        val out = LinkedHashMap<String, List<Long>>()
        if (sp.contains(PL_INDEX)) {
            sp.getString(PL_INDEX, "").orEmpty().split("\n").filter { it.isNotBlank() }.forEach { n ->
                out[n] = decodeIds(sp.getString(PL_PREFIX + n, null))
            }
            return out
        }
        val legacy = sp.getString("pl_names", null) ?: return out
        legacy.split("\n").filter { it.isNotBlank() }.forEach { n ->
            out[n] = decodeIds(sp.getString("pl_$n", null))
        }
        val e = sp.edit()
        e.putString(PL_INDEX, out.keys.joinToString("\n"))
        out.forEach { (n, ids) -> e.putString(PL_PREFIX + n, encodeIds(ids)) }
        e.remove("pl_names")
        out.keys.forEach { n -> if (n != "names") e.remove("pl_$n") }
        e.apply()
        return out
    }

    private fun saveFav() { sp.edit().putString("fav", encodeIds(favorites)).apply() }

    private fun savePlaylists() {
        val e = sp.edit()
        e.putString(PL_INDEX, playlists.keys.joinToString("\n"))
        playlists.forEach { (n, ids) -> e.putString(PL_PREFIX + n, encodeIds(ids)) }
        e.apply()
    }

    private companion object {
        const val PL_INDEX = "pl_index"
        const val PL_PREFIX = "plx_"
    }

    fun cleanName(n: String): String = n.replace('\n', ' ').trim().take(40)

    fun toggleFav(id: Long) {
        favorites = if (id in favorites) favorites - id else favorites + id
        notePath(id)
        saveFav()
    }

    fun createPlaylist(name: String): String? {
        val n = cleanName(name)
        if (n.isEmpty()) return null
        if (n !in playlists) {
            playlists = playlists + (n to emptyList())
            savePlaylists()
        }
        return n
    }

    fun renamePlaylist(old: String, new: String): Boolean {
        val renamed = renameKey(playlists, old, cleanName(new)) ?: return false
        playlists = renamed
        sp.edit().remove(PL_PREFIX + old).apply()
        savePlaylists()
        return true
    }

    /** عدّادات التشغيل (الخدمة بتكتب والواجهة بتقرا). */
    val counts = PlayCounts(ctx)

    /** آخر ما اتشغّل (الخدمة بتكتب والواجهة بتقرا). */
    val history = PlayHistory(ctx)

    fun deletePlaylist(name: String) {
        playlists = playlists - name
        sp.edit().remove(PL_PREFIX + name).apply()
        savePlaylists()
    }

    fun addToPlaylist(name: String, id: Long) {
        val cur = playlists[name] ?: return
        if (id in cur) return
        playlists = playlists + (name to (cur + id))
        notePath(id)
        savePlaylists()
    }

    /** إضافة مجموعة مرة واحدة (حفظ واحد بدل حفظ لكل أغنية). */
    fun addAllToPlaylist(name: String, ids: List<Long>) {
        val cur = playlists[name] ?: return
        val add = ids.filter { it !in cur }
        if (add.isEmpty()) return
        playlists = playlists + (name to (cur + add))
        add.forEach { notePath(it) }
        savePlaylists()
    }

    /** رجّع أغنية لمكانها في القايمة (للتراجع بعد الحذف). */
    fun insertIntoPlaylist(name: String, id: Long, index: Int) {
        val cur = playlists[name] ?: return
        if (id in cur) return
        val at = index.coerceIn(0, cur.size)
        playlists = playlists + (name to (cur.take(at) + id + cur.drop(at)))
        notePath(id)
        savePlaylists()
    }

    fun removeFromPlaylist(name: String, id: Long) {
        val cur = playlists[name] ?: return
        playlists = playlists + (name to (cur - id))
        savePlaylists()
    }
}

/** وصول الخدمة للمفضّلة (نفس الـ prefs بتاعة [Store]) من غير Compose state. */
class FavoritesAccess(ctx: Context) {
    val prefs: SharedPreferences = ctx.getSharedPreferences("zest_player", Context.MODE_PRIVATE)

    fun ids(): List<Long> = decodeIds(prefs.getString("fav", null))

    /** بيبدّل حالة الأغنية ويرجّع true لو بقت مفضّلة. */
    fun toggle(id: Long): Boolean {
        val cur = ids()
        val now = id !in cur
        prefs.edit().putString("fav", encodeIds(if (now) cur + id else cur - id)).apply()
        return now
    }
}

/** "كمّل من حيث وقفت": الخدمة بتكتب فيه والواجهة بتقرا منه لما الطابور يبقى فاضي. */
class ResumeStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("zest_player_resume", Context.MODE_PRIVATE)

    fun ids(): List<Long> = decodeIds(sp.getString("ids", null))
    fun meta(): ResumeMeta? = decodeMeta(sp.getString("meta", null))

    // الـ ids ممكن تبقى آلاف: بنكتبها بس لما الطابور يتغيّر، والـ meta الصغيرة بتتكتب كتير.
    fun saveIds(ids: List<Long>) { sp.edit().putString("ids", encodeIds(ids)).apply() }
    fun saveMeta(m: ResumeMeta) { sp.edit().putString("meta", encodeMeta(m)).apply() }
}

/** عدّاد تشغيل لكل أغنية، لقايمة "الأكثر تشغيلًا". */
class PlayCounts(ctx: Context) {
    private val sp = ctx.getSharedPreferences("zest_player_plays", Context.MODE_PRIVATE)

    fun inc(id: Long) { sp.edit().putInt("p$id", sp.getInt("p$id", 0) + 1).putLong("t$id", System.currentTimeMillis()).apply() }

    fun count(id: Long): Int = sp.getInt("p$id", 0)

    /** آخر مرة اتشغّلت فيها الأغنية (0 لو معروفش، مثلًا عدّادات قديمة من غير توقيت). */
    fun lastPlayed(id: Long): Long = sp.getLong("t$id", 0L)

    fun top(n: Int): List<Long> {
        val m = HashMap<Long, Int>()
        for ((k, v) in sp.all) {
            if (k.startsWith("p") && v is Int) k.drop(1).toLongOrNull()?.let { m[it] = v }
        }
        return topIds(m, n)
    }

    fun clear() { sp.edit().clear().apply() }
}

/** آخر الأغاني اللي اتشغّلت (الأحدث أولًا، من غير تكرار، لحد [HISTORY_MAX]). */
class PlayHistory(ctx: Context) {
    private val sp = ctx.getSharedPreferences("zest_player_history", Context.MODE_PRIVATE)

    fun ids(): List<Long> = decodeIds(sp.getString("ids", null))

    fun push(id: Long) {
        if (id < 0) return
        sp.edit().putString("ids", encodeIds(pushHistory(ids(), id))).apply()
    }

    fun clear() { sp.edit().remove("ids").apply() }
}

/** إعدادات المشغّل (بتتقرا من الخدمة والواجهة). */
class PlayerSettings(ctx: Context) {
    private val sp = ctx.getSharedPreferences("zest_player_settings", Context.MODE_PRIVATE)

    /** أقل مدة للأغنية عشان تظهر في المكتبة (بالثواني). 0 = الكل. */
    var minDurationSec: Int
        get() = sp.getInt("min_dur", 30)
        set(v) { sp.edit().putInt("min_dur", v).apply() }

    /** كل الصوتيات (بودكاست/كتب صوتية/تسجيلات) بدل IS_MUSIC بس. الملفات الطويلة بتفتكر مكان الوقوف. */
    var allAudio: Boolean
        get() = sp.getBoolean("all_audio", false)
        set(v) { sp.edit().putBoolean("all_audio", v).apply() }

    var speed: Float
        get() = sp.getFloat("speed", 1f)
        set(v) { sp.edit().putFloat("speed", v).apply() }

    var skipSilence: Boolean
        get() = sp.getBoolean("skip_silence", false)
        set(v) { sp.edit().putBoolean("skip_silence", v).apply() }

    /** مجلدات مخفية من المكتبة (المجلد وكل اللي جواه). */
    var excludedFolders: Set<String>
        get() = decodeFolders(sp.getString("excluded", null))
        set(v) { sp.edit().putString("excluded", encodeFolders(v)).apply() }

    /** مدة الـ fade بين الأغاني بالثواني (0 = مقفول). */
    var fadeSec: Int
        get() = sp.getInt("fade_sec", 0)
        set(v) { sp.edit().putInt("fade_sec", v).apply() }

    /** تطبيع الصوت من ReplayGain tags لو الملف فيها. */
    var normalize: Boolean
        get() = sp.getBoolean("normalize", false)
        set(v) { sp.edit().putBoolean("normalize", v).apply() }

    /** عرض الوقت المتبقي بدل المدة الكاملة في شاشة التشغيل. */
    var showRemaining: Boolean
        get() = sp.getBoolean("show_remaining", false)
        set(v) { sp.edit().putBoolean("show_remaining", v).apply() }

    /** تلميح الإيماءات في شاشة التشغيل بيظهر مرة واحدة بس. */
    var gestureHintSeen: Boolean
        get() = sp.getBoolean("gesture_hint_seen", false)
        set(v) { sp.edit().putBoolean("gesture_hint_seen", v).apply() }

    /** آخر تاب مفتوح في المكتبة (اسم enum [LibTab]). */
    var lastTab: String
        get() = sp.getString("last_tab", "SONGS") ?: "SONGS"
        set(v) { sp.edit().putString("last_tab", v).apply() }

    /** ترتيب تابات Artists و Albums (اسم enum [GroupSort]). */
    var groupSort: String
        get() = sp.getString("group_sort", GroupSort.NAME.name) ?: GroupSort.NAME.name
        set(v) { sp.edit().putString("group_sort", v).apply() }

    /** خلفية سودا كاملة (شاشات AMOLED) بتوهّج أخف. */
    var amoled: Boolean
        get() = sp.getBoolean("amoled", false)
        set(v) { sp.edit().putBoolean("amoled", v).apply() }

    /** وضع فاتح بدل Aurora الداكن. */
    var lightTheme: Boolean
        get() = sp.getBoolean("light_theme", false)
        set(v) { sp.edit().putBoolean("light_theme", v).apply() }

    /** فلتر الطول وفلتر الصيغة في تاب Songs (بيتحفظوا بين مرات التشغيل). */
    var durFilter: Int
        get() = sp.getInt("dur_filter", 0)
        set(v) { sp.edit().putInt("dur_filter", v).apply() }
    var fmtFilter: String
        get() = sp.getString("fmt_filter", "all") ?: "all"
        set(v) { sp.edit().putString("fmt_filter", v).apply() }

    /** ترتيب قوايم التشغيل: NAME / NEWEST / COUNT. */
    var playlistSort: String
        get() = sp.getString("playlist_sort", "NAME") ?: "NAME"
        set(v) { sp.edit().putString("playlist_sort", v).apply() }

    /** الثيم يتبع وضع النظام (فاتح/داكن). */
    var followSystem: Boolean
        get() = sp.getBoolean("follow_system_theme", false)
        set(v) { sp.edit().putBoolean("follow_system_theme", v).apply() }

    /** ترتيب تاب Songs (اسم enum [SongSort]). */
    var songSort: String
        get() = sp.getString("song_sort", SongSort.TITLE.name) ?: SongSort.TITLE.name
        set(v) { sp.edit().putString("song_sort", v).apply() }

    /** يشغّل تلقائيًا لما سماعة تتوصل. */
    var startOnHeadset: Boolean
        get() = sp.getBoolean("start_on_headset", false)
        set(v) { sp.edit().putBoolean("start_on_headset", v).apply() }

    /** Balance بين السماعتين: -1 شمال بس .. +1 يمين بس. */
    var balance: Float
        get() = clampBalance(sp.getFloat("balance", 0f))
        set(v) { sp.edit().putFloat("balance", clampBalance(v)).apply() }

    /** Mono: دمج القناتين (للسماعة الواحدة وضعاف السمع). */
    var mono: Boolean
        get() = sp.getBoolean("mono", false)
        set(v) { sp.edit().putBoolean("mono", v).apply() }

    /** ألوان Material You (أندرويد 12+) بدل ألوان Aurora. */
    var dynamicColor: Boolean
        get() = sp.getBoolean("dynamic_color", false)
        set(v) { sp.edit().putBoolean("dynamic_color", v).apply() }

    /** pill "روح للأغنية الشغالة" في قوايم الأغاني. */
    var locatePill: Boolean
        get() = sp.getBoolean("locate_pill", true)
        set(v) { sp.edit().putBoolean("locate_pill", v).apply() }

    /** إجراء "مسح الأغنية" في قايمة الأغنية. */
    var deleteAction: Boolean
        get() = sp.getBoolean("delete_action", true)
        set(v) { sp.edit().putBoolean("delete_action", v).apply() }

    /** الخلفية الملوّنة تتحرك وتنبض مع الأغنية الشغالة. */
    var animatedTheme: Boolean
        get() = sp.getBoolean("animated_theme", false)
        set(v) { sp.edit().putBoolean("animated_theme", v).apply() }

    /** ثيم التطبيق يمشي مع لون غلاف الأغنية الشغالة. */
    var coverTheme: Boolean
        get() = sp.getBoolean("cover_theme", false)
        set(v) { sp.edit().putBoolean("cover_theme", v).apply() }

    /** رقم لون الثيم (Aurora). */
    var colorTheme: Int
        get() = sp.getInt("color_theme", 0)
        set(v) { sp.edit().putInt("color_theme", v).apply() }

    var npStyle: Int
        get() = sp.getInt("np_style", 0)
        set(v) { sp.edit().putInt("np_style", v).apply() }

    var waveStyle: Int
        get() = sp.getInt("wave_style", 0)
        set(v) { sp.edit().putInt("wave_style", v).apply() }

    var waveform: Boolean
        get() = sp.getBoolean("waveform", true)
        set(v) { sp.edit().putBoolean("waveform", v).apply() }

    /** Visualizer على غلاف الأغنية. */
    var visualizer: Boolean
        get() = sp.getBoolean("visualizer", false)
        set(v) { sp.edit().putBoolean("visualizer", v).apply() }

    /** مجلد (SAF tree uri) فيه ملفات .lrc. على أندرويد 11+ التطبيق مش بيقدر يقرا .lrc جنب الأغاني من غير ده. */
    var lyricsTree: String?
        get() = sp.getString("lyrics_tree", null)?.takeIf { it.isNotBlank() }
        set(v) { sp.edit().apply { if (v == null) remove("lyrics_tree") else putString("lyrics_tree", v) }.apply() }

    /** أزرار أكبر لشاشة التشغيل (وضع سيارة / سهولة لمس). */
    var carMode: Boolean
        get() = sp.getBoolean("car_mode", false)
        set(v) { sp.edit().putBoolean("car_mode", v).apply() }

    /** إخفاء تسجيلات الصوت (Voice Recorder / Recordings...) من تاب Songs. مفعّل افتراضيًا. */
    var hideRecordings: Boolean
        get() = sp.getBoolean("hide_recordings", true)
        set(v) { sp.edit().putBoolean("hide_recordings", v).apply() }

    /** عرض الألبومات شبكة بدل قائمة. */
    var albumGrid: Boolean
        get() = sp.getBoolean("album_grid", true)
        set(v) { sp.edit().putBoolean("album_grid", v).apply() }

    /** تشغيل متواصل بدون فجوة (لو الـ player يدعمه). */
    var gapless: Boolean
        get() = sp.getBoolean("gapless", true)
        set(v) { sp.edit().putBoolean("gapless", v).apply() }
}

/**
 * مكان الوقوف لكل ملف طويل (بودكاست/كتاب صوتي): id -> "مكان|مدة". بيتكتب من الخدمة بس لما "كل الصوتيات" شغّال.
 * بنحتفظ بآخر [MAX] ملف بس عشان الـ prefs متكبرش.
 */
class LongFormPositions(ctx: Context) {
    private val sp = ctx.getSharedPreferences("zest_player_longpos", Context.MODE_PRIVATE)

    fun get(id: Long): Pair<Long, Long>? = decodeLongPos(sp.getString("p$id", null))

    fun isTracked(id: Long): Boolean = sp.contains("p$id")

    fun save(id: Long, positionMs: Long, durationMs: Long) {
        val e = sp.edit().putString("p$id", encodeLongPos(positionMs, durationMs)).putLong("t$id", System.currentTimeMillis())
        // تنظيف: لو زادوا عن الحد نشيل الأقدم
        // التنظيف بيتعمل بس لو الملف ده جديد (مش متتبّع قبل كده)، فالحفظ المتكرر لنفس الملف مبيقراش الـ prefs كلها
        if (!sp.contains("p$id")) {
            val all = sp.all
            val ids = all.entries.filter { it.key.startsWith("t") && it.value is Long }.map { it.key.drop(1) to (it.value as Long) }
            if (ids.size >= MAX) ids.sortedBy { it.second }.take(ids.size - MAX + 1).forEach { (i, _) -> e.remove("p$i").remove("t$i") }
        }
        e.apply()
    }

    fun clear(id: Long) { sp.edit().remove("p$id").remove("t$id").apply() }

    private companion object { const val MAX = 300 }
}
