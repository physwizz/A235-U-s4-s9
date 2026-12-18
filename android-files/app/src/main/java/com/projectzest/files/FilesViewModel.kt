package com.projectzest.files

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EditState(val path: String, val name: String, val text: String, val charset: String = "UTF-8")
data class InfoState(
    val item: FileItem,
    val perms: String?,
    val sha: String?,
    val md5: String?,
    val selinux: String?,
    val times: String?,
    val exif: String?,
    val note: String?,
)
data class DiffState(val title: String, val lines: List<DiffLine>, val warn: Boolean = false, val onConfirm: (() -> Unit)? = null)
data class TextViewState(val title: String, val text: String, val apkItem: FileItem? = null)

enum class Sub {
    HUB, TERMINAL, STORAGE, TRASH, AUDIT, MOUNTS, BUILDPROP, DEVICE, APPS, LOGCAT, MODULES, SNAPSHOTS, SETTINGS, DESIGNS, RECENT, CONTENT, IMAGES,
    // quick tools
    REBOOT, PROPS, ART, PROCS, KERNEL, THERMAL, DISPLAY, SECURITY, CRASHES,
    // easy tools
    FREEZE, FSCK,
    // second easy batch
    ORGANIZE, PRIVACY, SELINUX, BATTERY, BATCH,
    // third easy batch
    HASHCHECK, ROMAUDIT, ZIPBUILD, WRITERS,
    // fourth easy batch
    ROMCMP, VAULT, BOOTTIME, DEBLOAT, CHARGEMON,
    // fifth easy batch
    GAMESAVES, HOSTS, APPOPS, BINDS, APKTOOLS,
    // sixth easy batch
    CLEAN, WIZARD, BOOTGUARD, TILES,
    // seventh batch
    PERF, BOOTIMG, SYSAPP, BOOTANIM, APPDATA,
    // eighth batch
    SATURATION, FLOATMON,
    // ninth batch: root centre
    ROOTSTATUS, MODMGR, SUMGR, DENYLIST, ROOTLOGS, PANIC, SEPOLICY,
    // tenth batch: root prep
    ROOTPREP, BOOTPATCH,
    // root health check
    HEALTH,
    // eleventh batch
    GAMEMODE, NETUSAGE, WAKELOCKS, PRIVDNS, FIREWALL, HIDDENSET, MIGRATE, EXTSTORAGE, LOGTAIL, PRIVACYPAGE,
    // twelfth batch
    QUEUE, JUNK, SHIZUKU,
    // developer page
    DEVELOPER,
    // Settings > App icon
    APPICON,
}

private const val ASYNC_SORT_MIN = 1500

/** Hidden / type filter, folders first, then the chosen order (same result wherever it runs). */
internal fun sortItems(raw: List<FileItem>, showHidden: Boolean, category: Cat, sortBy: SortBy): List<FileItem> =
    raw.asSequence()
        .filter { showHidden || !it.name.startsWith(".") }
        .filter { it.isDir || category.matches(it.name) }
        .sortedWith(
            compareByDescending<FileItem> { it.isDir }.then(
                when (sortBy) {
                    SortBy.NAME -> Comparator<FileItem> { x, y -> String.CASE_INSENSITIVE_ORDER.compare(x.name, y.name) }
                    SortBy.SIZE -> compareByDescending<FileItem> { it.size }
                    SortBy.DATE -> compareByDescending<FileItem> { it.modified }
                }
            )
        )
        .toList()

enum class Cat(val exts: Set<String>) {
    ALL(emptySet()),
    IMAGES(setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")),
    VIDEO(setOf("mp4", "mkv", "3gp", "webm", "mov", "avi")),
    AUDIO(setOf("mp3", "m4a", "ogg", "wav", "flac", "aac", "opus")),
    DOCS(setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "odt", "csv")),
    APPS(setOf("apk", "xapk", "apks")),
    ARCHIVES(setOf("zip", "rar", "7z", "tar", "gz", "tgz"));

    fun matches(name: String) = this == ALL || name.substringAfterLast('.', "").lowercase() in exts
}

/** /storage/<volume>: the top of a storage volume (built once; canGoUp is read by the header on every redraw). */
private val STORAGE_ROOT = Regex("^/storage/[^/]+$")

class FilesViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("state", Context.MODE_PRIVATE)

    /** Shared storage root (/storage/emulated/0). Without root the user cannot go above it. */
    val base: String = Environment.getExternalStorageDirectory().absolutePath

    var path by mutableStateOf(base)
        private set
    private var raw by mutableStateOf<List<FileItem>>(emptyList())
    /** Cache key ("0|/path" or "1|/path") of the folder that [raw] holds; declared up here because init code reads it. */
    private var rawKey = ""
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var rootMode by mutableStateOf(false)
        private set
    var showHidden by mutableStateOf(false)
        private set
    var sortBy by mutableStateOf(SortBy.NAME)
        private set
    var query by mutableStateOf("")
    var category by mutableStateOf(Cat.ALL)
    var selected by mutableStateOf<Set<String>>(emptySet())
        private set
    var clipboard by mutableStateOf<List<String>>(emptyList())
        private set
    var clipCut by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var toOpen by mutableStateOf<File?>(null)
    var toShare by mutableStateOf<File?>(null)
    var toOpenWith by mutableStateOf<File?>(null)
    var editing by mutableStateOf<EditState?>(null)
        private set
    var info by mutableStateOf<InfoState?>(null)
    var viewer by mutableStateOf<TextViewState?>(null)
    var arc by mutableStateOf<ArcState?>(null)
    var diff by mutableStateOf<DiffState?>(null)
    private var subState by mutableStateOf<Sub?>(null)
    var sub: Sub?
        get() = subState
        set(v) { if (v == null) dockSub = null; subState = v }
    /** Tool opened from the bottom bar: Back returns to the file list, not to the Tools hub. */
    var dockSub: Sub? = null
    // twelfth batch: name clash dialog before a paste, and the CBZ / PDF / font viewer
    var conflict by mutableStateOf<ConflictState?>(null)
    var readerFile by mutableStateOf<File?>(null)
    var readerName by mutableStateOf("")
    /** original path (readerFile can be a cache copy in root mode): key for "last page" */
    var readerPath by mutableStateOf("")
    // Tools hub: kept here (not in the screen) so opening a tool and coming back lands on the same spot
    var hubQuery by mutableStateOf("")
    var hubCatSel by mutableStateOf("")   // selected category chip ("" = all)
    val hubListState = LazyListState()
    val hubGridState = LazyGridState()
    // Storage analysis: last result per (tab + folder + root), so coming back is instant. "Refresh" rescans.
    internal val storageCache: MutableMap<String, List<Row3>> = object : LinkedHashMap<String, List<Row3>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Row3>>?) = size > 24
    }
    var imageList by mutableStateOf<List<FileItem>>(emptyList())
        private set
    var imageIndex by mutableStateOf(0)
        private set
    var undoOffer by mutableStateOf<List<String>>(emptyList())

    // ---- settings (all remembered)
    var themeMode by mutableStateOf(prefs.getString("theme", "system") ?: "system")
    var designStyle by mutableStateOf(offeredDesign(prefs.getString("design", "paper") ?: "paper"))
    var toolsLayout by mutableStateOf(prefs.getString("toolslayout", "home") ?: "home")
    /** Top bar design (HeaderStyle key); "classic" = the bar the app had before. */
    var headerStyle by mutableStateOf(HeaderStyle.of(prefs.getString("header", "classic") ?: "classic").key)
    /** Design of the place and file-type chip rows (ChipStyle key); "classic" = Material filter chips. */
    var chipStyle by mutableStateOf(ChipStyle.of(prefs.getString("chips", "classic") ?: "classic").key)
    var expert by mutableStateOf(prefs.getBoolean("expert", true))
    var gridMode by mutableStateOf(prefs.getBoolean("grid", false))
    var compact by mutableStateOf(prefs.getBoolean("compact", false))
    var bentoTiles by mutableStateOf(prefs.getBoolean("bentoTiles", false))
    /** Show the floating dark bottom bar (only with Bento tiles); off = normal + button instead. */
    var showDock by mutableStateOf(prefs.getBoolean("showDock", true))
    val dockOn: Boolean get() = showDock
    /** Custom colour (ARGB int) of the red root-mode top bar; 0 = the theme's own red. */
    var rootBarColor by mutableStateOf(prefs.getInt("rootBarColor", 0))
    /** Custom colour (ARGB int) of the floating bottom bar; 0 = the theme's own (dark / light inverse) colour. */
    var dockColor by mutableStateOf(prefs.getInt("dockColor", 0))
    /** Custom colour (ARGB int) of the storage panel at the top of the list; 0 = the theme's own. */
    var storageColor by mutableStateOf(prefs.getInt("storageColor", 0))
    /** Design of the Internal / SD card tiles (StorageStyle key); "classic" = the tile the app always had. */
    var storageStyle by mutableStateOf(StorageStyle.of(prefs.getString("storageStyle", "classic") ?: "classic").key)
    /** Design of the three-dot menu (MenuStyle key); "classic" = the menu the app always had. */
    var menuStyle by mutableStateOf(MenuStyle.of(prefs.getString("menuStyle", "classic") ?: "classic").key)
    /** Design of the floating bottom bar (DockStyle key); "classic" = the pill the app always had. */
    var dockStyle by mutableStateOf(DockStyle.of(prefs.getString("dockStyle", "classic") ?: "classic").key)
    /** Home page: hide the internal-storage tile / the root quick folders / the Storage and Downloads chips. */
    var unpinStorage by mutableStateOf(prefs.getBoolean("unpinStorage", false))
    var unpinSuggested by mutableStateOf(prefs.getBoolean("unpinSuggested", false))
    var unpinPlaces by mutableStateOf(prefs.getBoolean("unpinPlaces", false))
    /** Home page: hide the whole row of quick places (Storage, Downloads, /, /data ...) / the row of file-type filters (All, Images ...). */
    var hidePlaceChips by mutableStateOf(prefs.getBoolean("hidePlaceChips", false))
    var hideTypeChips by mutableStateOf(prefs.getBoolean("hideTypeChips", false))
    /** Material You colours from the wallpaper (Android 12+); replaces the colours of the chosen design. */
    var dynamicColor by mutableStateOf(prefs.getBoolean("dynamicColor", false))
    var fullScreen by mutableStateOf(prefs.getBoolean("fullScreen", true))
    var fullNav by mutableStateOf(prefs.getBoolean("fullNav", true))
    var gestures by mutableStateOf(prefs.getBoolean("gestures", false))
    var rootProtect by mutableStateOf(prefs.getBoolean("rootProtect", false))
    var fontScale by mutableStateOf(prefs.getFloat("font", 1f))
    var tourDone by mutableStateOf(prefs.getBoolean("tour", false))
    /** Accent colour key from [Accent] ("" = the theme's own colours). */
    var accent by mutableStateOf(prefs.getString("accent", "") ?: "")
    /** First-use hint on the Tools hub ("long-press to pin") has been dismissed. */
    var hubTipDone by mutableStateOf(prefs.getBoolean("hubtip", false))
    fun dismissHubTip() { hubTipDone = true; prefs.edit().putBoolean("hubtip", true).apply() }
    var dryRun by mutableStateOf(false)

    fun saveSettings() {
        prefs.edit()
            .putString("accent", accent).putString("theme", themeMode).putString("design", designStyle).putString("toolslayout", toolsLayout).putString("header", headerStyle).putString("chips", chipStyle).putBoolean("expert", expert).putBoolean("grid", gridMode)
            .putBoolean("compact", compact).putBoolean("bentoTiles", bentoTiles).putBoolean("showDock", showDock).putBoolean("dynamicColor", dynamicColor).putBoolean("fullScreen", fullScreen).putBoolean("fullNav", fullNav).putBoolean("gestures", gestures)
            .putBoolean("rootProtect", rootProtect).putFloat("font", fontScale).putBoolean("tour", tourDone)
            .putInt("rootBarColor", rootBarColor).putInt("dockColor", dockColor).putInt("storageColor", storageColor).putString("storageStyle", storageStyle).putString("menuStyle", menuStyle).putString("dockStyle", dockStyle)
            .putBoolean("unpinStorage", unpinStorage).putBoolean("unpinSuggested", unpinSuggested).putBoolean("unpinPlaces", unpinPlaces).putBoolean("hidePlaceChips", hidePlaceChips).putBoolean("hideTypeChips", hideTypeChips)
            .apply()
    }

    // ---- lists remembered between runs
    private fun lines(k: String): List<String> = (prefs.getString(k, "") ?: "").split("\n").filter { it.isNotBlank() }
    private fun saveLines(k: String, l: List<String>) { prefs.edit().putString(k, l.joinToString("\n")).apply() }
    private fun jsonMap(k: String): Map<String, String> {
        val o = runCatching { JSONObject(prefs.getString(k, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val m = HashMap<String, String>()
        val keys = o.keys()
        while (keys.hasNext()) { val key = keys.next(); m[key] = o.optString(key) }
        return m
    }
    private fun saveMap(k: String, m: Map<String, String>) { prefs.edit().putString(k, JSONObject(m).toString()).apply() }

    var favorites by mutableStateOf(lines("fav"))
        private set
    var locks by mutableStateOf(lines("locks"))
        private set
    var recent by mutableStateOf(lines("recent"))
        private set

    // Tools hub: pinned tools (long-press) and the last tools opened
    var toolFavs by mutableStateOf(lines("toolfav"))
        private set
    var toolRecent by mutableStateOf(lines("toolrecent"))
        private set
    fun openTool(s: Sub) {
        toolRecent = (listOf(s.name) + toolRecent.filter { it != s.name }).take(6)
        saveLines("toolrecent", toolRecent)
        if (!rootMode) viewModelScope.launch(Dispatchers.IO) { HomeShortcuts.refreshDynamic(app, path, s.name) }
        sub = s
    }
    /** File the "Follow live" screen starts on (set from the file menu, read once by the screen). */
    var tailPath by mutableStateOf<String?>(null)
    fun followLive(item: FileItem) { tailPath = item.path; openTool(Sub.LOGTAIL) }
    fun toggleToolFav(name: String) {
        toolFavs = if (name in toolFavs) toolFavs - name else toolFavs + name
        saveLines("toolfav", toolFavs)
    }
    var history by mutableStateOf(lines("history"))
        private set
    var freezeGroups by mutableStateOf<Map<String, List<String>>>(emptyMap())   // filled by loadHeavyPrefs() (JSON parse, off the main thread)
    fun saveFreezeGroups(g: Map<String, List<String>>) {
        freezeGroups = g
        prefs.edit().putString("freezeGroups", FreezeGroups.toJson(g)).apply()
    }

    var organizeRules by mutableStateOf(lines("organize"))   // "src<TAB>exts<TAB>dest"
    fun saveOrganize(l: List<String>) { organizeRules = l; saveLines("organize", l) }

    // boot time analyzer (idea 33): saved runs, newest first ("label TAB seconds TAB cmd=ms;cmd=ms")
    var bootRuns by mutableStateOf(lines("bootRuns"))
    fun saveBootRuns(l: List<String>) { bootRuns = l; saveLines("bootRuns", l) }

    // hosts editor (idea 2): names of switched-off lists and the allow list; bind mounts (idea 44): "src<TAB>dest"
    var hostsOff by mutableStateOf(lines("hostsOff"))
    fun saveHostsOff(l: List<String>) { hostsOff = l; saveLines("hostsOff", l) }
    var hostsAllow by mutableStateOf(lines("hostsAllow"))
    fun saveHostsAllow(l: List<String>) { hostsAllow = l; saveLines("hostsAllow", l) }
    var binds by mutableStateOf(lines("binds"))
    fun saveBinds(l: List<String>) { binds = l; saveLines("binds", l) }

    // deep cleaner (idea 28): keep list; auto snapshot (idea 10); flash wizard (idea 72); quick settings tiles (idea 27)
    var cleanKeep by mutableStateOf(lines("cleanKeep"))
    fun saveCleanKeep(l: List<String>) { cleanKeep = l; saveLines("cleanKeep", l) }
    var autoSnap by mutableStateOf(prefs.getBoolean("autoSnap", true))
    fun changeAutoSnap(on: Boolean) { autoSnap = on; prefs.edit().putBoolean("autoSnap", on).apply() }
    var wizardDone by mutableStateOf(lines("wizardDone"))
    fun saveWizardDone(l: List<String>) { wizardDone = l; saveLines("wizardDone", l) }
    var wizardPhase by mutableStateOf(prefs.getString("wizardPhase", "PRE") ?: "PRE")
    fun saveWizardPhase(p: String) { wizardPhase = p; prefs.edit().putString("wizardPhase", p).apply() }
    var tiles by mutableStateOf(List(QuickTiles.SLOTS) { prefs.getString(QuickTiles.key(it), "") ?: "" })
    fun saveTile(i: Int, line: String) {
        tiles = tiles.toMutableList().also { it[i] = line }
        prefs.edit().putString(QuickTiles.key(i), line).apply()
    }

    // integrity check (idea 24): extra paths to watch and the saved baseline ("hash  path" lines)
    var hashFiles by mutableStateOf(lines("hashFiles"))
    fun saveHashFiles(l: List<String>) { hashFiles = l; saveLines("hashFiles", l) }
    var hashBase by mutableStateOf(prefs.getString("hashBase", "") ?: "")
    var hashBaseTime by mutableStateOf(prefs.getString("hashBaseTime", "") ?: "")
    fun saveHashBase(text: String, time: String) {
        hashBase = text; hashBaseTime = time
        prefs.edit().putString("hashBase", text).putString("hashBaseTime", time).apply()
    }

    var snippets by mutableStateOf(lines("snippets"))   // "name<TAB>command"
        private set
    var aliases by mutableStateOf(lines("aliases"))     // "name=path"
        private set
    var tags by mutableStateOf<Map<String, String>>(emptyMap())          // path -> colour index 1..6
        private set
    var notes by mutableStateOf<Map<String, String>>(emptyMap())        // path -> note
        private set

    /** Named shortcuts on the home page (name to path), stored as "name=path" lines. */
    private fun parseLinks(l: List<String>): List<Pair<String, String>> =
        l.mapNotNull { s -> val i = s.indexOf('='); if (i <= 0) null else s.substring(0, i) to s.substring(i + 1) }.filter { it.second.startsWith("/") }
    var homeLinks by mutableStateOf(parseLinks(lines("homelinks")))
        private set
    private fun saveLinks() = saveLines("homelinks", homeLinks.map { it.first + "=" + it.second })
    private fun linkName(name: String, path: String) = name.trim().replace('=', '-').replace('\n', ' ').ifEmpty { path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" } }
    fun addHomeLink(name: String, path: String) {
        val p = path.trim().let { if (it.length > 1) it.trimEnd('/') else it }
        if (!p.startsWith("/")) return
        homeLinks = homeLinks.filter { it.second != p } + (linkName(name, p) to p)
        saveLinks()
    }
    fun updateHomeLink(i: Int, name: String, path: String) {
        val p = path.trim().let { if (it.length > 1) it.trimEnd('/') else it }
        if (i !in homeLinks.indices || !p.startsWith("/")) return
        homeLinks = homeLinks.toMutableList().also { it[i] = linkName(name, p) to p }
        saveLinks()
    }
    fun removeHomeLink(i: Int) {
        if (i !in homeLinks.indices) return
        homeLinks = homeLinks.filterIndexed { k, _ -> k != i }
        saveLinks()
    }

    fun toggleFavorite(p: String) {
        favorites = if (p in favorites) favorites - p else favorites + p
        saveLines("fav", favorites)
    }
    fun toggleLock(p: String) {
        locks = if (p in locks) locks - p else locks + p
        saveLines("locks", locks)
    }
    fun setTag(p: String, color: Int) {
        tags = if (color == 0) tags - p else tags + (p to color.toString())
        saveMap("tags", tags)
    }
    fun setNote(p: String, text: String) {
        notes = if (text.isBlank()) notes - p else notes + (p to text.trim())
        saveMap("notes", notes)
    }
    private fun addRecent(p: String) {
        recent = (listOf(p) + recent.filter { it != p }).take(30)
        saveLines("recent", recent)
    }
    fun addHistory(cmd: String) {
        history = (listOf(cmd) + history.filter { it != cmd }).take(50)
        saveLines("history", history)
    }
    fun addSnippet(name: String, cmd: String) {
        if (name.isBlank() || cmd.isBlank()) return
        snippets = snippets.filter { !it.startsWith("$name\t") } + "$name\t$cmd"
        saveLines("snippets", snippets)
    }
    fun removeSnippet(line: String) { snippets = snippets - line; saveLines("snippets", snippets) }
    fun addAlias(name: String, target: String) {
        val n = name.trim().removePrefix("$")
        if (!Regex("^[A-Za-z0-9_]+$").matches(n) || target.isBlank()) { message = tr("Alias: letters/digits only", "الاسم المختصر: حروف وأرقام بس"); return }
        aliases = aliases.filter { !it.startsWith("$n=") } + "$n=${target.trim()}"
        saveLines("aliases", aliases)
    }
    fun removeAlias(line: String) { aliases = aliases - line; saveLines("aliases", aliases) }
    fun expandAliases(cmd: String): String {
        var out = cmd
        for (a in aliases) {
            val i = a.indexOf('=')
            if (i > 0) out = out.replace("$" + a.substring(0, i), a.substring(i + 1))
        }
        return out
    }

    // ---- tabs
    val tabs = mutableStateListOf<String>()
    var tabIndex by mutableStateOf(0)
        private set

    /** The search text actually applied: follows [query], a moment later while typing in a big folder. */
    private var appliedQuery by mutableStateOf("")

    /**
     * Current folder filtered (hidden, type chip) and sorted; does not depend on the search, so typing never re-sorts.
     * Small folders are sorted right here. A big folder is sorted on a background thread once its first sort is done:
     * while the newer list is being sorted, the previous result of the same folder stays on screen, so filling a big
     * folder batch by batch (and every sort or filter change) does not stall the UI thread.
     */
    private val sortedRaw: List<FileItem> by derivedStateOf {
        val r = raw
        if (r.size <= ASYNC_SORT_MIN) {
            sortItems(r, showHidden, category, sortBy)
        } else {
            val a = sortedAsync
            if (a != null && a.inp.raw === r && a.inp.hidden == showHidden && a.inp.cat == category && a.inp.by == sortBy) a.out
            else if (a != null && a.inp.key == rawKey) a.out
            else Perf.time("sort ${r.size} (first)") { sortItems(r, showHidden, category, sortBy) }
        }
    }

    private class SortIn(val raw: List<FileItem>, val key: String, val hidden: Boolean, val cat: Cat, val by: SortBy)
    private class SortOut(val inp: SortIn, val out: List<FileItem>)
    private var sortedAsync by mutableStateOf<SortOut?>(null)

    val visible by derivedStateOf {
        val q = appliedQuery.trim()
        if (q.isEmpty()) sortedRaw else sortedRaw.filter { it.name.contains(q, ignoreCase = true) }
    }

    /** Number of files of a type in the current folder (for the file counts on the filter chips). */
    private val catCounts: Map<Cat, Int> by derivedStateOf {
        // one walk over the folder for all chips (it used to be one walk per chip on every recomposition)
        val hidden = showHidden
        val counts = IntArray(Cat.entries.size)
        for (it in raw) {
            if (it.isDir || (!hidden && it.name.startsWith("."))) continue
            val ext = it.name.substringAfterLast('.', "").lowercase()
            for (c in Cat.entries) if (c == Cat.ALL || ext in c.exts) counts[c.ordinal]++
        }
        Cat.entries.associateWith { counts[it.ordinal] }
    }
    fun catCount(c: Cat): Int = catCounts[c] ?: 0

    init {
        // restore the last folder (inside shared storage only), sorting and hidden-files choice
        val p = prefs.getString("path", null)
        if (p != null && (p == base || p.startsWith("$base/")) && File(p).isDirectory) path = p
        showHidden = prefs.getBoolean("hidden", false)
        sortBy = runCatching { SortBy.valueOf(prefs.getString("sort", "NAME") ?: "NAME") }.getOrDefault(SortBy.NAME)
        tabs.add(path)
        Thumbs.attach(app.cacheDir)
        loadHeavyPrefs()
        // big folders: sort on a background thread (see sortedRaw)
        viewModelScope.launch {
            snapshotFlow { SortIn(raw, rawKey, showHidden, category, sortBy) }.collectLatest { inp ->
                if (inp.raw.size <= ASYNC_SORT_MIN) return@collectLatest
                val out = withContext(Dispatchers.Default) { Perf.time("sort ${inp.raw.size} (background)") { sortItems(inp.raw, inp.hidden, inp.cat, inp.by) } }
                sortedAsync = SortOut(inp, out)
            }
        }
        // search: apply what is typed after a short pause in big folders, at once in small ones and when cleared
        viewModelScope.launch {
            snapshotFlow { query }.collectLatest { q ->
                if (q.isNotEmpty() && raw.size > 300) delay(160)
                appliedQuery = q
            }
        }
        // file-name index (fast search by name): rebuilt when empty or old, and the folder on screen is watched for changes
        viewModelScope.launch(Dispatchers.IO) { runCatching { NameIndexSync.ensureFresh(app, base) } }
        viewModelScope.launch {
            snapshotFlow { path }.collect { p -> NameIndexSync.watch(app, p); NameIndexSync.touched(app, p) }
        }
        // root mode was on when the app was closed: turn it on again without asking (not when "protect root" asks for authentication)
        if (prefs.getBoolean("rootOn", false) && !rootProtect) enableRoot(silent = true)
        // background transfers: refresh the list and report when a job ends
        Transfers.onFinished = { j ->
            dropStamps()
            load()
            when (j.state) {
                Transfers.State.DONE -> message = tr("Done: ", "خلص: ") + j.title()
                Transfers.State.FAILED -> message = s(R.string.failed, (j.result ?: "").take(200))
                else -> Unit
            }
        }
    }

    /** Tags, notes and freeze groups are JSON: parse them on a worker so the first frame does not wait for it. */
    private fun loadHeavyPrefs() {
        viewModelScope.launch {
            val (t, n, f) = withContext(Dispatchers.IO) {
                Triple(jsonMap("tags"), jsonMap("notes"), FreezeGroups.parse(prefs.getString("freezeGroups", "") ?: ""))
            }
            // keep anything the person already changed while this was loading
            tags = t + tags
            notes = n + notes
            freezeGroups = f + freezeGroups
        }
    }

    private fun persist() {
        prefs.edit().putString("path", path).putBoolean("hidden", showHidden).putString("sort", sortBy.name).apply()
    }

    fun toggleHidden() { showHidden = !showHidden; persist() }
    fun setSort(s: SortBy) { sortBy = s; persist() }

    /** true when root mode is on and a selected item lives in a system / app-data area */
    val deleteIsRisky: Boolean get() = rootMode && selected.any { Fs.isProtected(it) }

    val canGoUp: Boolean get() = if (rootMode) path != "/" else path != base && !STORAGE_ROOT.matches(path)

    private var job: Job? = null

    /** /storage/emulated must always show the internal storage folder ("0"), even when the listing comes back empty or without it. */
    private fun emulatedView(items: List<FileItem>): List<FileItem> {
        val zero = File(base)
        if (items.any { it.path == base }) return items
        return items + FileItem(zero.name, base, true, 0L, zero.lastModified())
    }

    private fun s(id: Int, vararg a: Any): String = getApplication<Application>().getString(id, *a)
    private val app: Application get() = getApplication<Application>()

    // Folders opened recently, so going back is instant; the real listing still runs and replaces it (stale-while-revalidate).
    private val dirCache = object : LinkedHashMap<String, List<FileItem>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<FileItem>>?) = size > 40
    }

    // Folder time (seconds) + when it was listed, per cache key: lets a revisit skip re-reading an unchanged folder.
    private val stamps = HashMap<String, Pair<Long, Long>>()
    private val stampTrustMs = 120_000L
    private val MEM_FOLDER_MAX = 12000
    private val MEM_TOTAL_MAX = 60000

    /** Forget every "unchanged" stamp: after the app itself changed files, the next visit always re-reads. */
    private fun dropStamps() = stamps.clear()

    private fun keep(key: String, items: List<FileItem>, stamp: Long?) {
        if (items.size <= MEM_FOLDER_MAX) dirCache[key] = items else dirCache.remove(key)
        if (stamp != null && items.size <= MEM_FOLDER_MAX) stamps[key] = stamp to System.currentTimeMillis() else stamps.remove(key)
        // many small folders or a few huge ones: keep the total number of kept entries bounded, oldest folders go first
        var total = dirCache.values.sumOf { it.size }
        if (total > MEM_TOTAL_MAX) {
            val it = dirCache.entries.iterator()
            while (total > MEM_TOTAL_MAX && dirCache.size > 1 && it.hasNext()) {
                val e = it.next()
                if (e.key == key) continue
                total -= e.value.size
                stamps.remove(e.key)
                it.remove()
            }
        }
    }

    // Folders being read because a finger is on them (see [warm]); load() waits for that read instead of starting another.
    private val warming = HashMap<String, kotlinx.coroutines.Deferred<Pair<Result<List<FileItem>>, Long?>>>()

    /** [force] = show the loading state even when a saved copy is on screen (pull to refresh). */
    fun load(force: Boolean = false) {
        job?.cancel()
        job = viewModelScope.launch {
            val t0 = System.nanoTime()
            val p = path
            val r = rootMode
            val key = (if (r) "1|" else "0|") + p
            var cached = dirCache[key]
            if (cached == null) {
                loading = true
                error = null
                cached = withContext(Dispatchers.IO) { Perf.time("disk cache read $key") { DirDiskCache.read(app.cacheDir, key) } }
                // a disk copy can be older than a read-ahead stamp: never treat it as "unchanged"
                cached?.let { dirCache[key] = it; stamps.remove(key) }
            }
            // show the saved copy at once when this is a different folder from the one on screen
            if (cached != null && key != rawKey) { raw = cached!!; rawKey = key }
            loading = cached == null || force
            error = null
            prefetchJob?.cancel()
            val emulated = r && p == File(base).parent
            // folder unchanged since it was listed a moment ago: nothing to re-read
            if (cached != null && !force) {
                val st = stamps[key]
                if (st != null && System.currentTimeMillis() - st.second < stampTrustMs) {
                    val now = withContext(Dispatchers.IO) { Fs.dirStamp(p, r) }
                    if (now != null && now == st.first) { loading = false; Perf.since("load $key (unchanged)", t0); watch(p, r); prefetch(p, r); return@launch }
                }
            }
            // big folder with nothing on screen yet: show each batch as soon as it is read
            val me = coroutineContext[Job]
            val finished = java.util.concurrent.atomic.AtomicBoolean(false)
            val onPartial: ((List<FileItem>) -> Unit)? = if ((cached == null || force) && !emulated) { part ->
                viewModelScope.launch(Dispatchers.Main) {
                    if (!finished.get() && me?.isActive == true && path == p && rootMode == r) {
                        raw = part; rawKey = key; loading = false
                    }
                }
            } else null
            val early = if (force) null else warming.remove(key)
            val (res, stamp) = early?.await() ?: withContext(Dispatchers.IO) { Fs.listStamped(p, r, onPartial) }
            finished.set(true)
            res.map { if (emulated) emulatedView(it) else it }.onSuccess {
                raw = it; rawKey = key; error = null
                keep(key, it, stamp)
                Perf.since("load $key (${it.size} items)", t0)
                watch(p, r)
                prefetch(p, r)
                val list = it
                val shortcutFolder = if (!r) p else null
                viewModelScope.launch(Dispatchers.IO) {
                    DirDiskCache.write(app.cacheDir, key, list)
                    HomeShortcuts.refreshDynamic(app, shortcutFolder, toolRecent.firstOrNull())
                }
            }.onFailure {
                raw = emptyList(); rawKey = ""; dirCache.remove(key); stamps.remove(key)
                viewModelScope.launch(Dispatchers.IO) { DirDiskCache.remove(app.cacheDir, key) }
                error = it.message ?: s(R.string.err_open)
            }
            loading = false
        }
    }

    /** The list found a finger on [path]: warm it when it is a folder of the current list. */
    fun warmIfDir(path: String) {
        if (visible.any { it.path == path && it.isDir }) warm(path)
    }

    /** A finger just touched the folder [dir]: start reading it now, so opening it a moment later is instant. */
    fun warm(dir: String) {
        val r = rootMode
        val k = (if (r) "1|" else "0|") + dir
        if (dir == path || warming.containsKey(k) || lockFor(dir) != null) return
        // root-shell folders cost a su command: read ahead only when that still leaves a free root session for the next tap
        if (!Fs.canListPlain(dir, r) && Shell.rootFree() < 2) return
        val st = stamps[k]
        if (dirCache.containsKey(k) && st != null && System.currentTimeMillis() - st.second < stampTrustMs) return
        val d = viewModelScope.async(Dispatchers.IO) { Fs.listStamped(dir, r) }
        warming[k] = d
        viewModelScope.launch {
            val (res, stamp) = try { d.await() } catch (e: Throwable) { return@launch }
            // if load() took it over, load() also stores it; otherwise keep it for later
            if (warming[k] === d) {
                warming.remove(k)
                res.onSuccess { keep(k, it, stamp) }
            }
        }
    }

    // ---- live refresh: the folder on screen is watched (folders read with the plain file API only). A change drops the
    // "unchanged" shortcut at once and reloads quietly after a short pause. The stamp check in load() stays as the safety
    // net, because inotify on shared storage can miss changes made by other apps.
    private var watcher: android.os.FileObserver? = null
    private var watchedKey = ""
    private var autoRefresh: Job? = null
    private var lastAutoRefresh = 0L
    private var appVisible = true

    /** Called by the activity (start / stop): nothing is watched or reloaded while the app is not on screen. */
    fun setVisible(visible: Boolean) {
        appVisible = visible
        if (!visible) { unwatch(); return }
        if (watcher == null) watch(path, rootMode)
    }

    private fun unwatch() {
        autoRefresh?.cancel()
        watcher?.stopWatching()
        watcher = null
        watchedKey = ""
    }

    private fun watch(p: String, r: Boolean) {
        if (!appVisible) return
        val k = (if (r) "1|" else "0|") + p
        if (!Fs.canListPlain(p, r)) { unwatch(); return }
        if (watchedKey == k && watcher != null) return
        unwatch()
        val mask = android.os.FileObserver.CREATE or android.os.FileObserver.DELETE or android.os.FileObserver.MOVED_FROM or
            android.os.FileObserver.MOVED_TO or android.os.FileObserver.CLOSE_WRITE or android.os.FileObserver.ATTRIB or
            android.os.FileObserver.DELETE_SELF or android.os.FileObserver.MOVE_SELF
        @Suppress("DEPRECATION")
        val w = object : android.os.FileObserver(p, mask) {
            override fun onEvent(event: Int, path: String?) { viewModelScope.launch { dirChanged(k, p, r) } }
        }
        try {
            w.startWatching()
            watcher = w
            watchedKey = k
        } catch (e: Throwable) {
            watcher = null
        }
    }

    private fun dirChanged(k: String, p: String, r: Boolean) {
        if (k != watchedKey || path != p || rootMode != r) return
        stamps.remove(k)
        autoRefresh?.cancel()
        autoRefresh = viewModelScope.launch {
            // at least 0.7 s after the last change, and never more than one quiet reload every 3 s (a log file written all the time)
            delay(maxOf(700L, 3000L - (System.currentTimeMillis() - lastAutoRefresh)))
            if (appVisible && k == watchedKey && path == p && rootMode == r && !loading) {
                lastAutoRefresh = System.currentTimeMillis()
                load()
            }
        }
    }

    override fun onCleared() {
        unwatch()
        super.onCleared()
    }

    // ---- read-ahead: the first folders on screen are listed in the background, so opening them is instant
    private var prefetchJob: Job? = null

    private fun prefetch(p: String, r: Boolean) {
        if (!Fs.canListPlain(p, r)) return // root-shell folders: keep the su session free for what you tap
        val dirs = visible.asSequence().filter { it.isDir && lockFor(it.path) == null }.map { it.path }.take(6).toList()
        if (dirs.isEmpty()) return
        prefetchJob = viewModelScope.launch {
            for (d in dirs) {
                if (path != p || rootMode != r) return@launch
                val k = (if (r) "1|" else "0|") + d
                if (dirCache.containsKey(k) || warming.containsKey(k) || !Fs.canListPlain(d, r)) continue
                val (res, stamp) = withContext(Dispatchers.IO) { Fs.listStamped(d, r) }
                res.onSuccess { if (!dirCache.containsKey(k)) keep(k, it, stamp) }
            }
        }
    }

    // ---- authentication (device PIN / pattern / fingerprint)
    var authAction by mutableStateOf<(() -> Unit)?>(null)
    private val unlocked = HashSet<String>()
    fun requestAuth(a: () -> Unit) { authAction = a }
    private fun lockFor(p: String): String? = locks.firstOrNull { p == it || p.startsWith("$it/") }

    private fun show(p: String) {
        path = p
        selected = emptySet()
        query = ""
        persist()
        load()
    }

    fun navigate(p: String) {
        val l = lockFor(p)
        if (l != null && l !in unlocked) {
            requestAuth { unlocked.add(l); navigate(p) }
            return
        }
        if (tabs.isNotEmpty()) tabs[tabIndex] = p
        show(p)
    }

    /** Called with a path from another app / shortcut: a folder opens, a file opens its folder. */
    fun openPathFromIntent(p: String) {
        val f = File(p)
        when {
            f.isDirectory -> navigate(p)
            f.isFile -> f.parent?.let { navigate(it) }
        }
    }

    fun up() {
        if (canGoUp) Fs.parent(path)?.let { navigate(it) }
    }

    fun newTab() { tabs.add(path); tabIndex = tabs.lastIndex }
    fun switchTab(i: Int) { if (i in tabs.indices) { tabIndex = i; show(tabs[i]) } }
    fun closeTab(i: Int) {
        if (tabs.size <= 1 || i !in tabs.indices) return
        tabs.removeAt(i)
        tabIndex = tabIndex.coerceIn(0, tabs.lastIndex)
        show(tabs[tabIndex])
    }

    fun volumes(): List<Pair<String, String>> =
        app.getExternalFilesDirs(null).filterNotNull()
            .map { it.absolutePath.substringBefore("/Android/") }
            .distinct().filter { it != base }
            .map { (File(it).name.ifEmpty { "SD" }) to it }

    fun setRoot(on: Boolean) {
        if (!on) {
            rootMode = false
            prefs.edit().putBoolean("rootOn", false).apply()
            if (!path.startsWith(base)) navigate(base)
            selected = emptySet()
            message = s(R.string.root_off)
            load()
            return
        }
        if (rootProtect) requestAuth { enableRoot() } else enableRoot()
    }

    /** [silent] = the automatic restore at app start: no message when it works or when root is not available. */
    private fun enableRoot(silent: Boolean = false) {
        viewModelScope.launch {
            loading = true
            val ok = withContext(Dispatchers.IO) { Shell.hasRoot() }
            if (ok) {
                Shell.prewarmRoot() // a second su shell starts in the background while the first folder loads
                rootMode = true
                prefs.edit().putBoolean("rootOn", true).apply()   // remembered: root mode comes back by itself next time
                if (!silent) message = s(R.string.root_on)
                load()
            } else {
                loading = false
                if (!silent) message = s(R.string.root_denied)
            }
        }
    }

    // ---- selection / clipboard
    fun toggle(p: String) { selected = if (p in selected) selected - p else selected + p }
    fun clearSelection() { selected = emptySet() }
    fun selectAll() { selected = visible.map { it.path }.toSet() }
    fun copySelection(cut: Boolean) { clipboard = selected.toList(); clipCut = cut; selected = emptySet() }
    fun copyOne(p: String) { clipboard = listOf(p); clipCut = false }
    fun clearClipboard() { clipboard = emptyList() }

    // ---- operations: queued one after another, logged, and cancellable
    var pending by mutableStateOf(0)
        private set
    private val opLock = Mutex()
    private var cancelled = false

    fun cancelOps() { cancelled = true; Shell.cancel() }

    private fun op(action: String, desc: String, block: (Boolean) -> String?) {
        if (dryRun) {
            message = tr("Dry-run, nothing changed: $desc", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت: $desc")
            selected = emptySet()
            return
        }
        val r = rootMode
        pending++
        viewModelScope.launch {
            try {
                opLock.withLock {
                    if (cancelled) return@withLock
                    loading = true
                    val e = withContext(Dispatchers.IO) {
                        val res = block(r)
                        Audit.add(app, r, action, desc, res)
                        res
                    }
                    selected = emptySet()
                    if (e != null) message = s(R.string.failed, e)
                }
            } finally {
                pending--
                if (pending == 0) cancelled = false
                dropStamps()
                load()
            }
        }
    }

    private fun create(name: String, f: (String, Boolean) -> String?) {
        val n = name.trim()
        if (!Fs.validName(n)) { message = s(R.string.err_name); return }
        val target = Fs.join(path, n)
        val exists = s(R.string.err_exists)
        op("create", target) { r -> if (Fs.exists(target, r)) exists else f(target, r) }
    }

    fun createFolder(name: String) = create(name) { p, r -> Fs.mkdir(p, r) }
    fun createFile(name: String) = create(name) { p, r -> Fs.touch(p, r) }

    /** Moves to the in-app trash (so it can be undone), or deletes for good when [permanent] or already in the trash. */
    fun deleteSelected(permanent: Boolean = false) {
        val list = selected.toList()
        val b = base
        val inTrash = list.all { Trash.isInside(b, it) }
        if (permanent || inTrash) {
            op("delete", list.joinToString(", ")) { r ->
                if (r && autoSnap) list.filter { AutoSnap.needs(it) }.forEach { p -> AutoSnap.before(b, p)?.let { w -> Audit.add(app, true, "auto-snapshot", p, w) } }
                Fs.delete(list, r)
            }
        } else {
            op("trash", list.joinToString(", ")) { r -> Trash.move(list, b, r) }
            if (!dryRun) undoOffer = list
        }
    }

    fun undoDelete() {
        val wanted = undoOffer.toSet()
        undoOffer = emptyList()
        val b = base
        op("restore", "${wanted.size}") { r ->
            var first: String? = null
            val done = HashSet<String>()
            for (e in Trash.list(b, r)) {
                if (e.original in wanted && done.add(e.original)) {
                    val x = Trash.restore(e, b, r)
                    if (x != null && first == null) first = x
                }
            }
            first
        }
    }

    fun trashRestore(e: TrashEntry) { val b = base; op("restore", e.original) { r -> Trash.restore(e, b, r) } }
    fun trashPurge(e: TrashEntry) { val b = base; op("delete", e.original) { r -> Trash.purge(e, b, r) } }
    fun trashEmpty() { val b = base; op("empty-trash", b) { r -> Trash.empty(b, r) } }

    fun rename(item: FileItem, newName: String) {
        val n = newName.trim()
        if (!Fs.validName(n)) { message = s(R.string.err_name); return }
        if (n == item.name) return
        val target = Fs.join(Fs.parent(item.path) ?: "/", n)
        val exists = s(R.string.err_exists)
        op("rename", "${item.path} -> $n") { r -> if (Fs.exists(target, r)) exists else Fs.rename(item.path, target, r) }
    }

    fun bulkRename(items: List<FileItem>, template: String) {
        val probe = template.replace("{n}", "1").replace("{date}", "d").replace("{name}", "n")
        if (!Fs.validName(probe)) { message = s(R.string.err_name); return }
        val dir = path
        val date = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val exists = s(R.string.err_exists)
        op("bulk-rename", "${items.size} -> $template") { r ->
            var first: String? = null
            items.forEachIndexed { i, f ->
                val dot = f.name.lastIndexOf('.')
                val hasExt = dot > 0 && !f.isDir
                val stem = if (hasExt) f.name.substring(0, dot) else f.name
                val ext = if (hasExt) f.name.substring(dot) else ""
                val nn = template.replace("{n}", String.format(Locale.US, "%03d", i + 1))
                    .replace("{date}", date).replace("{name}", stem) + ext
                val target = Fs.join(dir, nn)
                val e = if (target == f.path) null else if (Fs.exists(target, r)) exists else Fs.rename(f.path, target, r)
                if (e != null && first == null) first = e
            }
            first
        }
    }

    fun paste() = pasteInto(path, null)

    /**
     * Paste goes through the transfer queue (background service with progress, pause, cancel, hash check).
     * Clashes are asked first; [force] picks root / Shizuku for a destination the normal list cannot reach.
     */
    fun pasteInto(dest: String, force: Elevation?) {
        val src = clipboard
        val cut = clipCut
        if (src.isEmpty()) return
        if (dryRun) { message = tr("Dry-run, nothing changed: ${src.size} -> $dest", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت: ${src.size} -> $dest"); return }
        if (src.any { dest == it || dest.startsWith("$it/") }) { message = s(R.string.err_into_self); return }
        val how = force ?: elevationFor(src + dest)
        viewModelScope.launch {
            val clashes = withContext(Dispatchers.IO) { clashesOf(src, dest, how) }
            val go: (Map<String, Resolution>) -> Unit = { d ->
                Transfers.enqueue(app, Transfers.newJob(if (cut) Transfers.Kind.MOVE else Transfers.Kind.COPY, src, dest, d, how))
                if (cut) clipboard = emptyList()
                message = tr("Added to Transfers", "اتضاف للنقل والنسخ")
            }
            if (clashes.isEmpty()) go(emptyMap())
            else conflict = ConflictState(ConflictPlan.Chooser(clashes), clashes.size, go)
        }
    }

    /** Copy without the clipboard (Shizuku page: "copy to Download/Zile"). Clashes keep both. */
    fun queueCopy(src: List<String>, dest: String, how: Elevation) {
        if (dryRun) { message = tr("Dry-run, nothing changed", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت"); return }
        Transfers.enqueue(app, Transfers.newJob(Transfers.Kind.COPY, src, dest, emptyMap(), how))
        message = tr("Added to Transfers", "اتضاف للنقل والنسخ")
    }

    /** Root mode wins; otherwise Shizuku only when a path is inside Android/data or obb (Android 11+) and Shizuku is ready. */
    private fun elevationFor(paths: List<String>): Elevation = when {
        rootMode -> Elevation.ROOT
        paths.any { ShizukuLogic.needsElevation(it, Build.VERSION.SDK_INT) } && ShizukuBridge.ready() -> Elevation.SHIZUKU
        else -> Elevation.NONE
    }

    private fun clashesOf(src: List<String>, dest: String, how: Elevation): List<ConflictPlan.Clash> {
        val out = ArrayList<ConflictPlan.Clash>()
        if (how == Elevation.NONE) {
            for (p in src) {
                val a = File(p); val b = File(dest, a.name)
                if (a.parentFile?.absolutePath == File(dest).absolutePath) continue   // same folder: copy keeps both by itself
                if (!b.exists()) continue
                out.add(ConflictPlan.Clash(p, a.name, a.isDirectory, b.isDirectory,
                    if (a.isFile) a.length() else 0, if (b.isFile) b.length() else 0, a.lastModified(), b.lastModified()))
            }
            return out
        }
        // one shell call: "name|src type|dst type|src size|dst size|src time|dst time" for every clash
        val script = src.joinToString("; ") { p ->
            val t = Fs.join(dest, p.trimEnd('/').substringAfterLast('/'))
            val qs = ShQuote.q(p); val qt = ShQuote.q(t)
            "if [ -e $qt ]; then echo \"$(basename $qs)|$( [ -d $qs ] && echo d || echo f)|$( [ -d $qt ] && echo d || echo f)|$(stat -c %s $qs 2>/dev/null)|$(stat -c %s $qt 2>/dev/null)|$(stat -c %Y $qs 2>/dev/null)|$(stat -c %Y $qt 2>/dev/null)|$qs\"; fi"
        }
        for (l in elevatedRun(script, how).out.lines()) {
            val f = l.split('|')
            if (f.size < 8) continue
            val p = f.subList(7, f.size).joinToString("|")
            if (p.substringBeforeLast('/') == dest) continue
            out.add(ConflictPlan.Clash(p, f[0], f[1] == "d", f[2] == "d",
                f[3].toLongOrNull() ?: 0, f[4].toLongOrNull() ?: 0, (f[5].toLongOrNull() ?: 0) * 1000, (f[6].toLongOrNull() ?: 0) * 1000))
        }
        return out
    }

    // ---- permissions / links / SELinux
    fun applyMode(item: FileItem, mode: String, recursive: Boolean) {
        val m = mode.trim()
        if (!Regex("^[0-7]{3,4}$").matches(m)) { message = s(R.string.err_mode); return }
        op("chmod", "$m ${item.path}${if (recursive) " (-R)" else ""}") { r -> Sys.chmod(item.path, m, recursive, r) }
    }
    fun applyOwner(item: FileItem, owner: String, recursive: Boolean) =
        op("chown", "$owner ${item.path}") { r -> Sys.chown(item.path, owner.trim(), recursive, r) }
    fun applyContext(item: FileItem, ctx: String, recursive: Boolean) =
        op("chcon", "$ctx ${item.path}") { _ -> Sys.chcon(item.path, ctx.trim(), recursive) }
    fun restoreContext(item: FileItem) = op("restorecon", item.path) { _ -> Sys.restorecon(item.path) }
    fun symlink(item: FileItem, linkName: String) {
        val n = linkName.trim()
        if (!Fs.validName(n)) { message = s(R.string.err_name); return }
        val link = Fs.join(path, n)
        op("symlink", "$link -> ${item.path}") { r -> Sys.symlink(item.path, link, r) }
    }

    // ---- archives
    fun compressSelected(zip: Boolean) {
        val list = selected.toList()
        val dest = path
        val label = if (list.size == 1) File(list[0]).name else File(dest).name.ifEmpty { "archive" }
        if (zip && !rootMode && !dryRun) {
            // plain zip goes to the background queue (progress, pause, cancel)
            viewModelScope.launch {
                val name = withContext(Dispatchers.IO) { Fs.uniqueName(dest, "$label.zip", false) }
                Transfers.enqueue(app, Transfers.newJob(Transfers.Kind.ZIP, list, Fs.join(dest, name), emptyMap(), Elevation.NONE))
                selected = emptySet()
                message = tr("Added to Transfers", "اتضاف للنقل والنسخ")
            }
            return
        }
        op("compress", "${list.size} -> $label") { r ->
            if (zip && !r) {
                val name = Fs.uniqueName(dest, "$label.zip", r)
                Archive.zip(list, File(Fs.join(dest, name)))
            } else {
                val name = Fs.uniqueName(dest, "$label.tar.gz", r)
                Archive.targz(list, Fs.join(dest, name), r)
            }
        }
    }

    fun extractHere(item: FileItem) {
        val dest = Fs.join(path, ArcReader.baseName(item.name))
        op("extract", "${item.path} -> $dest") { r ->
            if (Archive.isZip(item.name) || ArcReader.isSevenZ(item.name) || item.name.lowercase().let { it.endsWith("bz2") || it.endsWith("xz") || it.endsWith("tbz") }) {
                val f = Fs.prepareForOpen(app, item, r)
                if (f == null) s(R.string.cant_open)
                else if (!r) ArcReader.extract(f, File(dest), null)
                else {
                    val cache = File(app.cacheDir, "arcout").apply { deleteRecursively(); mkdirs() }
                    val e = ArcReader.extract(f, cache, null)
                        ?: Shell.run(Fs.copyOutCmd(cache.path, dest), true).errText()
                    cache.deleteRecursively()
                    e
                }
            } else Archive.untar(item.path, dest, r)
        }
    }

    // ---- in-app archive browser (zip / tar* / 7z)
    private val arcCopies = java.util.concurrent.ConcurrentHashMap<String, File>()
    fun openArchive(item: FileItem) {
        val r = rootMode
        viewModelScope.launch {
            loading = true
            val key = "${item.path}|${item.size}|${item.modified}"
            val prep = withContext(Dispatchers.IO) {
                runCatching {
                    // same archive, unchanged since last time: reuse the list (and the root copy when it is still there)
                    val hit = ArcReader.cached(key)
                    val direct = File(item.path)
                    val copy = arcCopies[key]
                    // readable as is (always without root, and on /sdcard with all-files access): no copy to the cache
                    val f = when {
                        direct.canRead() -> direct
                        copy != null && copy.canRead() -> copy
                        else -> Fs.prepareForOpen(app, item, r) ?: error(s(R.string.cant_open))
                    }
                    if (f != direct) arcCopies[key] = f
                    f to hit
                }
            }
            val (f, hit) = prep.getOrElse {
                loading = false
                message = it.message ?: s(R.string.cant_open)
                return@launch
            }
            if (hit != null) { loading = false; arc = ArcState(item, f, hit); return@launch }
            // tar.gz / xz / bz2 must be read from start to end: open the browser now and fill it while reading
            val stream = ArcReader.isTarAny(item.name)
            val mine = { a: ArcState? -> a != null && a.item == item && a.listing }
            if (stream) { loading = false; arc = ArcState(item, f, emptyList(), listing = true) }
            val onPartial: ((List<ArcEntry>) -> Unit)? = if (!stream) null else { part ->
                viewModelScope.launch(Dispatchers.Main) { val a = arc; if (mine(a)) arc = a!!.copy(entries = part) }
            }
            val res = withContext(Dispatchers.IO) { runCatching { ArcReader.list(f, onPartial).also { ArcReader.store(key, it) } } }
            loading = false
            res.onSuccess { list ->
                if (!stream) arc = ArcState(item, f, list)
                else { val a = arc; if (mine(a)) arc = a!!.copy(entries = list, listing = false) } // closed meanwhile: stay closed
            }.onFailure {
                if (stream && mine(arc)) arc = null
                message = it.message ?: s(R.string.cant_open)
            }
        }
    }

    fun arcEnter(dir: String) { arc = arc?.let { it.copy(cwd = "$dir/", sel = emptySet()) } }

    /** Back: one folder up, or close the browser at the top. */
    fun arcUp() {
        val a = arc ?: return
        arc = if (a.cwd.isEmpty()) null
        else a.copy(cwd = a.cwd.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }, sel = emptySet())
    }

    fun arcToggle(p: String) { arc = arc?.let { it.copy(sel = if (p in it.sel) it.sel - p else it.sel + p) } }

    /** Extracts into a folder named after the archive, next to it in the folder being browsed. */
    fun arcExtract(onlySelected: Boolean) {
        val a = arc ?: return
        val only = if (onlySelected) a.sel else null
        val dest = Fs.join(path, ArcReader.baseName(a.item.name))
        message = tr("Extracting to $dest", "جاري الفك في $dest")
        op("extract", "${a.item.path} -> $dest") { r ->
            if (!r) ArcReader.extract(a.file, File(dest), only)
            else {
                val cache = File(app.cacheDir, "arcout").apply { deleteRecursively(); mkdirs() }
                val e = ArcReader.extract(a.file, cache, only)
                    ?: Shell.run(Fs.copyOutCmd(cache.path, dest), true).errText()
                cache.deleteRecursively()
                e
            }
        }
        arc = null
    }

    fun browseArchive(item: FileItem) {
        val r = rootMode
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                if (Archive.isZip(item.name)) {
                    val f = Fs.prepareForOpen(app, item, r)
                    if (f == null) "?" else Archive.listZip(f)
                } else Archive.listTar(item.path, r)
            }
            viewer = TextViewState(item.name, text)
        }
    }

    // ---- info / viewers
    fun showInfo(item: FileItem) {
        val r = rootMode
        viewModelScope.launch {
            val st = withContext(Dispatchers.IO) {
                val file = !item.isDir
                InfoState(
                    item = item,
                    perms = Fs.perms(item.path, r),
                    sha = if (file && item.size <= 200_000_000L) Fs.sha256(item.path, r) else null,
                    md5 = if (file && item.size <= 200_000_000L) Sys.md5(item.path, r) else null,
                    selinux = if (r) Sys.selinux(item.path, true) else null,
                    times = Sys.times(item.path, r),
                    exif = if (file && Thumbs.isImage(item.name) && !r) Viewers.exif(item.path) else null,
                    note = notes[item.path],
                )
            }
            info = st
        }
    }

    private fun bytesViewer(item: FileItem, title: String, max: Int, f: (ByteArray) -> String) {
        val r = rootMode
        viewModelScope.launch {
            loading = true
            val b = withContext(Dispatchers.IO) { Viewers.readBytes(app, item.path, r, max) }
            loading = false
            if (b == null) message = s(R.string.cant_open) else viewer = TextViewState(title, f(b))
        }
    }
    fun hexView(item: FileItem) = bytesViewer(item, "${item.name} (hex)", 65_536) { Viewers.hex(it) }
    fun stringsView(item: FileItem) = bytesViewer(item, "${item.name} (strings)", 2_000_000) { Viewers.strings(it) }

    fun apkView(item: FileItem) {
        val r = rootMode
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                Fs.prepareForOpen(app, item, r)?.let { Viewers.apkInfo(app, it.path) }
            }
            if (text == null) message = s(R.string.cant_open) else viewer = TextViewState(item.name, text, item)
        }
    }

    fun installApk(item: FileItem) = openExternal(item)

    fun openImage(item: FileItem) {
        val list = visible.filter { !it.isDir && Thumbs.isImage(it.name) }
        imageList = list
        imageIndex = list.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
        sub = Sub.IMAGES
    }

    // ---- sharing / opening with another app
    private fun prepare(item: FileItem, then: (File) -> Unit) {
        val r = rootMode
        viewModelScope.launch {
            val f = withContext(Dispatchers.IO) { Fs.prepareForOpen(app, item, r) }
            if (f == null) message = s(R.string.cant_open) else then(f)
        }
    }
    fun share(item: FileItem) = prepare(item) { toShare = it }
    fun openWith(item: FileItem) = prepare(item) { toOpenWith = it }

    // ---- comparing
    fun compareFiles(a: FileItem, b: FileItem) {
        val r = rootMode
        viewModelScope.launch {
            loading = true
            val res = withContext(Dispatchers.IO) {
                val x = Fs.readText(a.path, r, app.cacheDir)
                val y = Fs.readText(b.path, r, app.cacheDir)
                if (x.isSuccess && y.isSuccess) Diff.lines(x.getOrThrow().lines(), y.getOrThrow().lines()) else null
            }
            loading = false
            if (res == null) message = s(R.string.too_large)
            else diff = DiffState("${a.name}  <>  ${b.name}", res)
        }
    }

    fun compareFolders(a: FileItem, b: FileItem) {
        val r = rootMode
        viewModelScope.launch {
            loading = true
            val text = withContext(Dispatchers.IO) { Analyze.compareDirs(a.path, b.path, r) }
            loading = false
            viewer = TextViewState("${a.name}  <>  ${b.name}", text)
        }
    }

    // ---- scripts and terminal
    fun runScript(item: FileItem, asRoot: Boolean) {
        viewModelScope.launch {
            loading = true
            val cmd = "cd ${Shell.q(Fs.parent(item.path) ?: "/")} && sh ${Shell.q(item.path)} 2>&1"
            val text = if (dryRun) {
                "[dry-run]\n$cmd"
            } else {
                withContext(Dispatchers.IO) {
                    val res = Shell.run(cmd, asRoot)
                    Audit.add(app, asRoot, "run-script", item.path, if (res.ok) null else "exit ${res.code}")
                    res.out + (if (res.ok) "" else "\n[exit ${res.code}] ${res.err}")
                }
            }
            loading = false
            viewer = TextViewState(item.name, text)
            load()
        }
    }

    /** Runs a terminal line in the current folder. Returns the text to print. */
    suspend fun execTerminal(cmd: String, asRoot: Boolean): String {
        val expanded = expandAliases(cmd)
        addHistory(cmd)
        val full = "cd ${Shell.q(path)} && $expanded"
        if (dryRun) return "[dry-run] ${if (asRoot) "su -c" else "sh -c"} $full"
        return withContext(Dispatchers.IO) {
            val res = Shell.run("$full 2>&1", asRoot)
            Audit.add(app, asRoot, "terminal", expanded, if (res.ok) null else "exit ${res.code}")
            res.out + (if (res.ok) "" else "\n[exit ${res.code}] ${res.err}")
        }
    }

    // ---- export the folder listing
    fun exportCsv() {
        val list = visible
        val dir = path
        val out = File(base, "Download")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        op("export-csv", dir) { _ ->
            try {
                out.mkdirs()
                val sb = StringBuilder("name,size,modified,type\n")
                for (f in list) {
                    sb.append('"').append(f.name.replace("\"", "\"\"")).append("\",")
                        .append(f.size).append(',').append(fmt.format(Date(f.modified))).append(',')
                        .append(if (f.isDir) "folder" else "file").append('\n')
                }
                File(out, (File(dir).name.ifEmpty { "root" }) + "_listing.csv").writeText(sb.toString())
                null
            } catch (e: Exception) {
                e.message ?: "error"
            }
        }
    }

    // ---- opening files
    fun openItem(item: FileItem) {
        if (item.isDir) { navigate(item.path); return }
        addRecent(item.path)
        when {
            Thumbs.isImage(item.name) && !rootMode -> openImage(item)
            Reader.kindOf(item.name) != null -> openReader(item)
            ArcReader.supported(item.name) -> openArchive(item)
            Fs.isTextLike(item.name) -> openEditor(item)
            else -> openExternal(item)
        }
    }

    private fun openExternal(item: FileItem) = prepare(item) { toOpen = it }

    /** CBZ / PDF / TTF / OTF open in Zile's own viewer ("Open with" still offers other apps). */
    fun openReader(item: FileItem) = prepare(item) { readerName = item.name; readerPath = item.path; readerFile = it }

    fun openEditor(item: FileItem, charset: String = "UTF-8") {
        val r = rootMode
        viewModelScope.launch {
            loading = true
            val cs = runCatching { Charset.forName(charset) }.getOrDefault(Charsets.UTF_8)
            val res = withContext(Dispatchers.IO) { Fs.readText(item.path, r, app.cacheDir, cs) }
            loading = false
            res.onSuccess { editing = EditState(item.path, item.name, it, charset) }
                .onFailure {
                    message = if (it.message == "too_large") s(R.string.too_large)
                    else s(R.string.failed, it.message ?: "")
                }
        }
    }

    fun closeEditor() { editing = null }

    /** Shows what changed first; the file is only written after the user confirms. */
    fun requestSave(text: String) {
        val e = editing ?: return
        val d = Diff.lines(e.text.lines(), text.lines())
        if (Diff.changeCount(d) == 0) { message = tr("No changes", "مفيش تعديلات"); return }
        diff = DiffState(
            title = e.name,
            lines = d,
            warn = rootMode && Fs.isProtected(e.path),
            onConfirm = { saveEditor(text) },
        )
    }

    fun saveEditor(text: String) {
        val e = editing ?: return
        val r = rootMode
        val cs = runCatching { Charset.forName(e.charset) }.getOrDefault(Charsets.UTF_8)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                if (r && autoSnap && AutoSnap.needs(e.path)) AutoSnap.before(base, e.path)?.let { w -> Audit.add(app, true, "auto-snapshot", e.path, w) }
                val x = Fs.writeText(e.path, text, r, app.cacheDir, cs)
                Audit.add(app, r, "edit", e.path, x.exceptionOrNull()?.message)
                x
            }
            if (res.isSuccess) {
                dropStamps() // saving in place does not move the folder time
                editing = e.copy(text = text)
                message = s(R.string.saved)
            } else {
                message = s(R.string.failed, res.exceptionOrNull()?.message ?: "")
            }
        }
    }

    // ---- export / import settings
    private fun settingsFile() = File(File(base, "Download"), "zest_files_settings.json")

    fun exportSettings() {
        try {
            val o = JSONObject()
            o.put("fav", JSONArray(favorites)).put("snippets", JSONArray(snippets)).put("aliases", JSONArray(aliases))
                .put("locks", JSONArray(locks)).put("tags", JSONObject(tags)).put("notes", JSONObject(notes))
                .put("accent", accent).put("theme", themeMode).put("design", designStyle).put("toolslayout", toolsLayout).put("header", headerStyle).put("chips", chipStyle).put("expert", expert).put("grid", gridMode).put("compact", compact).put("bentoTiles", bentoTiles).put("showDock", showDock).put("fullScreen", fullScreen).put("fullNav", fullNav)
                .put("gestures", gestures).put("font", fontScale.toDouble()).put("rootBarColor", rootBarColor).put("dockColor", dockColor).put("storageColor", storageColor).put("storageStyle", storageStyle).put("menuStyle", menuStyle).put("dockStyle", dockStyle).put("unpinStorage", unpinStorage).put("unpinSuggested", unpinSuggested).put("unpinPlaces", unpinPlaces).put("hidePlaceChips", hidePlaceChips).put("hideTypeChips", hideTypeChips)
                .put("homelinks", JSONArray(homeLinks.map { it.first + "=" + it.second }))
            settingsFile().parentFile?.mkdirs()
            settingsFile().writeText(o.toString(2))
            message = tr("Saved to Download/zest_files_settings.json", "اتحفظ في Download/zest_files_settings.json")
        } catch (e: Exception) {
            message = s(R.string.failed, e.message ?: "")
        }
    }

    fun importSettings() {
        try {
            val o = JSONObject(settingsFile().readText())
            fun arr(k: String): List<String> {
                val a = o.optJSONArray(k) ?: return emptyList()
                return (0 until a.length()).map { a.optString(it) }
            }
            fun map(k: String): Map<String, String> {
                val m = HashMap<String, String>()
                val j = o.optJSONObject(k) ?: return m
                val it = j.keys()
                while (it.hasNext()) { val key = it.next(); m[key] = j.optString(key) }
                return m
            }
            favorites = arr("fav"); saveLines("fav", favorites)
            if (o.has("homelinks")) { homeLinks = parseLinks(arr("homelinks")); saveLinks() }
            snippets = arr("snippets"); saveLines("snippets", snippets)
            aliases = arr("aliases"); saveLines("aliases", aliases)
            locks = arr("locks"); saveLines("locks", locks)
            tags = map("tags"); saveMap("tags", tags)
            notes = map("notes"); saveMap("notes", notes)
            themeMode = o.optString("theme", themeMode)
            designStyle = offeredDesign(o.optString("design", designStyle))
            accent = o.optString("accent", accent)
            toolsLayout = o.optString("toolslayout", toolsLayout)
            headerStyle = HeaderStyle.of(o.optString("header", headerStyle)).key
            chipStyle = ChipStyle.of(o.optString("chips", chipStyle)).key
            expert = o.optBoolean("expert", expert)
            gridMode = o.optBoolean("grid", gridMode)
            compact = o.optBoolean("compact", compact)
            bentoTiles = o.optBoolean("bentoTiles", bentoTiles)
            showDock = o.optBoolean("showDock", showDock)
            fullScreen = o.optBoolean("fullScreen", fullScreen)
            fullNav = o.optBoolean("fullNav", fullNav)
            gestures = o.optBoolean("gestures", gestures)
            rootBarColor = o.optInt("rootBarColor", rootBarColor)
            dockColor = o.optInt("dockColor", dockColor)
            storageColor = o.optInt("storageColor", storageColor)
            storageStyle = StorageStyle.of(o.optString("storageStyle", storageStyle)).key
            menuStyle = MenuStyle.of(o.optString("menuStyle", menuStyle)).key
            dockStyle = DockStyle.of(o.optString("dockStyle", dockStyle)).key
            unpinStorage = o.optBoolean("unpinStorage", unpinStorage)
            unpinSuggested = o.optBoolean("unpinSuggested", unpinSuggested)
            unpinPlaces = o.optBoolean("unpinPlaces", unpinPlaces)
            hidePlaceChips = o.optBoolean("hidePlaceChips", hidePlaceChips)
            hideTypeChips = o.optBoolean("hideTypeChips", hideTypeChips)
            fontScale = o.optDouble("font", fontScale.toDouble()).toFloat()
            saveSettings()
            message = tr("Settings imported", "الإعدادات اتستوردت")
        } catch (e: Exception) {
            message = tr("No valid settings file in Download", "مفيش ملف إعدادات سليم في Download")
        }
    }
    // ---- shareable config (aliases, scripts, freeze groups)
    fun configText(): String = ConfigShare.build(aliases, snippets, freezeGroups)

    private fun configFile() = File(File(base, "Download"), ConfigShare.FILE_NAME)

    fun shareConfig() {
        try {
            val f = File(app.cacheDir, ConfigShare.FILE_NAME)
            f.writeText(configText())
            toShare = f
        } catch (e: Exception) {
            message = s(R.string.failed, e.message ?: "")
        }
    }

    fun saveConfigToDownload() {
        try {
            configFile().parentFile?.mkdirs()
            configFile().writeText(configText())
            message = tr("Saved to Download/${ConfigShare.FILE_NAME}", "اتحفظ في Download/${ConfigShare.FILE_NAME}")
        } catch (e: Exception) {
            message = s(R.string.failed, e.message ?: "")
        }
    }

    fun readConfigFromDownload(): String? = runCatching { configFile().readText() }.getOrNull()

    fun applyConfig(c: ConfigShare.Parsed, merge: Boolean) {
        aliases = if (merge) ConfigShare.mergeLines(aliases, c.aliases, ConfigShare::aliasKey) else c.aliases
        saveLines("aliases", aliases)
        snippets = if (merge) ConfigShare.mergeLines(snippets, c.snippets, ConfigShare::snippetKey) else c.snippets
        saveLines("snippets", snippets)
        saveFreezeGroups(if (merge) ConfigShare.mergeGroups(freezeGroups, c.groups) else c.groups)
        message = tr("Config imported", "الإعدادات اتستوردت")
    }
}
