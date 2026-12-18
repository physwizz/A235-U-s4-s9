package com.projectzest.launcher

import java.text.Collator

import java.util.Calendar

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val DOCK_MAX = 4

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = LauncherPrefs(app)

    var allApps by mutableStateOf<List<AppEntry>>(emptyList()); private set
    var accent by mutableStateOf(prefs.accent); private set
    var theme by mutableIntStateOf(prefs.theme); private set
    var columns by mutableIntStateOf(prefs.columns); private set
    var showLabels by mutableStateOf(prefs.showLabels); private set
    var favorites by mutableStateOf(prefs.favorites); private set
    var dock by mutableStateOf(prefs.dock); private set
    var hidden by mutableStateOf(prefs.hidden); private set
    var wallpaper by mutableStateOf(prefs.wallpaper); private set
    var iconShape by mutableIntStateOf(prefs.iconShape); private set
    var recents by mutableStateOf(prefs.recents); private set
    var iconPack by mutableStateOf(prefs.iconPack); private set

    var query by mutableStateOf("")
    var drawerOpen by mutableStateOf(false); private set
    var focusSearch by mutableStateOf(false); private set
    var settingsOpen by mutableStateOf(false)

    private var refreshJob: Job? = null // لازم قبل init لأنه بيستدعي refresh()
    private var packJob: Job? = null // لازم قبل init لنفس السبب

    // تحديث القايمة لما تطبيق يتثبت أو يتشال أو يتحدّث
    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            // إزالة حقيقية (مش تحديث): نضف مفاتيح التطبيق من كل القوايم
            val pkg = i?.data?.schemeSpecificPart
            if (i?.action == Intent.ACTION_PACKAGE_REMOVED && pkg != null && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) forget(pkg)
            // حزمة الأيقونات اتشالت: نرجع للأصلية. اتحدّثت: نقراها تاني
            if (pkg != null && pkg == iconPack) {
                if (i?.action == Intent.ACTION_PACKAGE_REMOVED && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) chooseIconPack("") else applyIconPack()
            }
            if (pkg != null) IconCache.evictPackage(pkg) else IconCache.clear()
            scheduleRefresh()
        }
    }

    // الـ broadcasts دي بتيجي ورا بعض (خصوصاً PACKAGE_CHANGED)، فبنجمّعها في تحديث واحد
    private var debounceJob: Job? = null
    private fun scheduleRefresh() {
        debounceJob?.cancel()
        debounceJob = viewModelScope.launch { delay(300); refresh() }
    }

    init {
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED) // تجميد/تفعيل
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(app, pkgReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
        weeklySnapshot()
        if (iconPack.isNotEmpty()) applyIconPack()
    }

    override fun onCleared() {
        try { getApplication<Application>().unregisterReceiver(pkgReceiver) } catch (e: Exception) { }
    }

    var focus by mutableStateOf(prefs.focus); private set
    var focusOn by mutableStateOf(prefs.focusOn); private set
    fun setFocusMode(v: Boolean) { focusOn = v; prefs.focusOn = v }
    fun toggleFocusApp(key: String) { focus = toggled(focus, key); prefs.focus = focus }
    var focusSchedule by mutableStateOf(prefs.focusSchedule); private set
    var focusFrom by mutableIntStateOf(prefs.focusFrom); private set
    var focusTo by mutableIntStateOf(prefs.focusTo); private set
    private var hour by mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
    fun tick() { hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    fun setSchedule(on: Boolean, from: Int = focusFrom, to: Int = focusTo) {
        focusSchedule = on; focusFrom = (from + 24) % 24; focusTo = (to + 24) % 24
        prefs.focusSchedule = on; prefs.focusFrom = focusFrom; prefs.focusTo = focusTo
    }
    val focusActive get() = focusOn || (focusSchedule && inHours(hour, focusFrom, focusTo))

    var doubleTap by mutableIntStateOf(prefs.doubleTap); private set
    fun chooseDoubleTap(v: Int) { doubleTap = v; prefs.doubleTap = v }

    var favRows by mutableIntStateOf(prefs.favRows); private set
    fun chooseFavRows(v: Int) { favRows = v; prefs.favRows = v }
    var sortByUse by mutableStateOf(prefs.sortByUse); private set
    fun chooseSortByUse(v: Boolean) { sortByUse = v; prefs.sortByUse = v }

    var showRecents by mutableStateOf(prefs.showRecents); private set
    fun chooseShowRecents(v: Boolean) { showRecents = v; prefs.showRecents = v }

    /** اسم فاضي = رجوع للاسم الأصلي. */
    fun rename(key: String, name: String) {
        val n = name.replace('\t', ' ').replace('\n', ' ').trim().take(30)
        prefs.names = if (n.isEmpty()) prefs.names - key else prefs.names + (key to n)
        refresh()
    }

    var onboarded by mutableStateOf(prefs.onboarded); private set
    /** يعرض شاشة الإيماءات تاني (من الإعدادات)، من غير ما يمسح أي حاجة. */
    fun showWelcome() { settingsOpen = false; onboarded = false }
    fun finishOnboarding() { onboarded = true; prefs.onboarded = true }

    fun blocked(key: String) = focusActive && key in focus

    fun byKey(key: String): AppEntry? = if (blocked(key)) null else allApps.firstOrNull { it.key == key }

    /** لو في تحديث شغال، بنلغيه ونبدأ الجديد (النتيجة القديمة بتتجاهل). */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { AppsRepo.load(getApplication<Application>()) }
            val names = prefs.names
            val collator = Collator.getInstance()
            allApps = list.map { a -> names[a.key]?.let { a.copy(label = it) } ?: a }
                .sortedWith { a, b -> collator.compare(a.label, b.label) }
            seedDefaults(list)
        }
    }

    /** أول مرة: الدوك من التطبيقات الافتراضية (اتصال/رسائل/متصفح/كاميرا) والشاشة الرئيسية من تطبيقات Zest لو متثبتة. */
    private fun seedDefaults(list: List<AppEntry>) {
        if (prefs.seeded || list.isEmpty()) return
        val pm = getApplication<Application>().packageManager
        fun pick(i: Intent): String? {
            val pkg = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName ?: return null
            if (pkg == "android") return null
            return list.firstOrNull { it.pkg == pkg }?.key
        }
        val d = listOfNotNull(
            pick(Intent(Intent.ACTION_DIAL)),
            pick(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))),
            pick(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
            pick(Intent(MediaStore.ACTION_IMAGE_CAPTURE)),
        ).distinct().take(DOCK_MAX)
        val fav = ZEST_PACKAGES.mapNotNull { p -> list.firstOrNull { it.pkg == p }?.key }
        dock = d; prefs.dock = d
        favorites = fav; prefs.favorites = fav
        prefs.seeded = true
    }

    fun openDrawer(focus: Boolean) { query = ""; focusSearch = focus || autoKeyboard; drawerOpen = true }
    fun closeDrawer() { drawerOpen = false; focusSearch = false; query = ""; hiddenUnlocked = false }
    /** وضع تعديل الرئيسية (One UI): بيتفتح بضغطة طويلة على فراغ. */
    var editOpen by mutableStateOf(false)
    fun closeAll() { openFolder = null; settingsOpen = false; editOpen = false; closeDrawer() }

    fun moveFavorite(key: String, d: Int) { favorites = moved(favorites, key, d) { byKey(it) != null }; prefs.favorites = favorites }
    /** ترتيب جديد من شاشة السحب: بنحافظ على أي مفاتيح قديمة مش ظاهرة في آخر القايمة. */
    fun setFavoritesOrder(order: List<String>) { favorites = order + favorites.filter { it !in order }; prefs.favorites = favorites }
    fun setDockOrder(order: List<String>) { dock = order + dock.filter { it !in order }; prefs.dock = dock }

    /** بتتحط من MainActivity: بتفتح معرض الصور لتطبيق معين. */
    var iconPicker: ((String) -> Unit)? = null

    fun setCustomIcon(key: String, uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { IconCache.saveCustom(getApplication<Application>(), key, uri) }
            if (ok) IconRev.rev++
            else android.widget.Toast.makeText(getApplication<Application>(), tr("الصورة دي مش مقروءة", "Couldn't read that image"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun moveDock(key: String, d: Int) { dock = moved(dock, key, d) { byKey(it) != null }; prefs.dock = dock }

    fun exportSettings(): String = prefs.export()

    /** false لو الملف مش نسخة صالحة. */
    fun importSettings(json: String): Boolean {
        snapshotNow() // عشان لو الاستيراد غلط، نرجّع اللي كان موجود
        return applyImport(json)
    }

    private fun applyImport(json: String): Boolean {
        if (!prefs.import(json)) return false
        reload()
        return true
    }

    fun resetAll() { snapshotNow(); prefs.reset(); IconCache.clearCustom(getApplication<Application>()); IconRev.rev++; reload() }

    private fun snapshotNow() {
        runCatching { Snapshots.save(getApplication<Application>(), prefs.export()); prefs.lastSnapshot = System.currentTimeMillis() }
    }

    /** يرجّع أحدث نسخة تلقائية (من غير ما ياخد نسخة جديدة، فالرجوع ليها ممكن يتكرر). */
    fun restoreSnapshot(): Boolean {
        val json = Snapshots.readLatest(getApplication<Application>()) ?: return false
        return applyImport(json)
    }

    // نسخة تلقائية كل أسبوع تقريباً (بتتاخد في الخلفية عند فتح اللانشر)
    private fun weeklySnapshot() {
        if (!prefs.seeded || !snapshotDue(prefs.lastSnapshot, System.currentTimeMillis())) return // أول تشغيل: لسه مفيش إعدادات تتحفظ
        viewModelScope.launch(Dispatchers.IO) { snapshotNow() }
    }

    var pins by mutableStateOf(prefs.pins); private set

    /** false لو الاختصارات المثبّتة وصلت للحد. */
    fun togglePin(pin: Pin): Boolean {
        val n = toggledPin(pins, pin)
        if (n == pins) return false
        pins = n; prefs.pins = n
        return true
    }

    /** الرئيسية العريضة (تابلت/أفقي) بتعرض أعمدة أكتر؛ HomeScreen هو اللي بيحدّدها. */
    var wide by mutableStateOf(false)
    val homeCols get() = columns + if (wide) 2 else 0

    var iconSize by mutableIntStateOf(prefs.iconSize); private set
    fun chooseIconSize(v: Int) { iconSize = v; prefs.iconSize = v }
    var showClock by mutableStateOf(prefs.showClock); private set
    fun chooseShowClock(v: Boolean) { showClock = v; prefs.showClock = v }
    var showGreeting by mutableStateOf(prefs.showGreeting); private set
    fun chooseShowGreeting(v: Boolean) { showGreeting = v; prefs.showGreeting = v }

    var autoKeyboard by mutableStateOf(prefs.autoKeyboard); private set
    fun chooseAutoKeyboard(v: Boolean) { autoKeyboard = v; prefs.autoKeyboard = v }
    var autoLaunch by mutableStateOf(prefs.autoLaunch); private set
    fun chooseAutoLaunch(v: Boolean) { autoLaunch = v; prefs.autoLaunch = v }
    var showSearch by mutableStateOf(prefs.showSearch); private set
    fun chooseShowSearch(v: Boolean) { showSearch = v; prefs.showSearch = v }

    var lockHidden by mutableStateOf(prefs.lockHidden); private set
    fun chooseLockHidden(v: Boolean) { lockHidden = v; prefs.lockHidden = v; hiddenUnlocked = false }
    /** بس طول ما الدروار/الإعدادات مفتوحين بعد ما المستخدم أكّد قفل الشاشة. */
    var hiddenUnlocked by mutableStateOf(false)

    var searchHistory by mutableStateOf(prefs.searchHistory); private set
    var saveHistory by mutableStateOf(prefs.saveHistory); private set
    fun chooseSaveHistory(v: Boolean) { saveHistory = v; prefs.saveHistory = v; if (!v) clearHistory() }
    fun clearHistory() { searchHistory = emptyList(); prefs.searchHistory = searchHistory }
    fun recordSearch(q: String) {
        val t = q.trim()
        if (!saveHistory || t.length < 2) return
        searchHistory = pushRecent(searchHistory, t, 8); prefs.searchHistory = searchHistory
    }

    var glassStyle by mutableIntStateOf(prefs.glassStyle); private set
    fun chooseGlassStyle(v: Int) { glassStyle = v; prefs.glassStyle = v }
    var glassLevel by mutableIntStateOf(prefs.glassLevel); private set
    fun chooseGlassLevel(v: Int) { glassLevel = v; prefs.glassLevel = v }
    var liquidMotion by mutableStateOf(prefs.liquidMotion); private set
    fun chooseLiquidMotion(v: Boolean) { liquidMotion = v; prefs.liquidMotion = v }

    var themedIcons by mutableStateOf(prefs.themedIcons); private set
    fun chooseThemedIcons(v: Boolean) { themedIcons = v; prefs.themedIcons = v }

    fun chooseIconPack(pkg: String) { iconPack = pkg; prefs.iconPack = pkg; applyIconPack() }

    /** بيقرا الحزمة في الخلفية، وبعدين بيمسح كاش الأيقونات عشان تتحمّل بالشكل الجديد. */
    private fun applyIconPack() {
        packJob?.cancel()
        packJob = viewModelScope.launch {
            val app = getApplication<Application>()
            val pack = iconPack
            IconPacks.current = if (pack.isEmpty()) null else withContext(Dispatchers.IO) { IconPacks.load(app, pack) }
            IconCache.clear()
            IconRev.rev++
        }
    }

    var twoSwipeUp by mutableIntStateOf(prefs.twoSwipeUp); private set
    fun chooseTwoSwipeUp(v: Int) { twoSwipeUp = v; prefs.twoSwipeUp = v }
    var twoSwipeDown by mutableIntStateOf(prefs.twoSwipeDown); private set
    fun chooseTwoSwipeDown(v: Int) { twoSwipeDown = v; prefs.twoSwipeDown = v }
    var biometric by mutableStateOf(prefs.biometric); private set
    fun chooseBiometric(v: Boolean) { biometric = v; prefs.biometric = v }
    var youIcons by mutableStateOf(prefs.youIcons); private set
    fun chooseYouIcons(v: Boolean) { youIcons = v; prefs.youIcons = v }
    /** ثيم جاهز: بيضبط اللون والخلفية والزجاج مرة واحدة (وبيقفل خلفية الجهاز عشان الثيم يبان). */
    fun applyPreset(pr: LookPreset) {
        updateAccent(pr.accent); updateTheme(pr.theme); updateWallpaper(false)
        chooseYouIcons(pr.accent == ACCENT_SYSTEM)
    }
    /** التصميم المختار من [DESIGNS] ("" = ولا واحد). بيغلب الثيم واللون لحد ما تختار ثيم/لون يدوي. */
    var design by mutableStateOf(prefs.design.takeIf { designById(it) != null } ?: ""); private set
    fun applyDesign(d: ZestDesign) {
        design = d.id; prefs.design = d.id
        updateWallpaper(d.wallpaper); chooseYouIcons(false); chooseThemedIcons(false)
        updateIconShape(d.iconShape); chooseGlassLevel(d.level)
        if (d.dim >= 0) chooseDim(d.dim)
        if (d.columns > 0) updateColumns(d.columns)
    }
    fun clearDesign() { if (design.isNotEmpty()) { design = ""; prefs.design = "" } }
    fun presetActive(pr: LookPreset): Boolean =
        design.isEmpty() && accent == pr.accent && theme == pr.theme && !wallpaper
    var iconSwipe by mutableStateOf(prefs.iconSwipe); private set
    fun chooseIconSwipe(v: Boolean) { iconSwipe = v; prefs.iconSwipe = v }
    var webSuggest by mutableStateOf(prefs.webSuggest); private set
    fun chooseWebSuggest(v: Boolean) { webSuggest = v; prefs.webSuggest = v }

    var showContacts by mutableStateOf(prefs.showContacts); private set
    fun chooseShowContacts(v: Boolean) { showContacts = v; prefs.showContacts = v }

    var showUsage by mutableStateOf(prefs.showUsage); private set
    fun chooseShowUsage(v: Boolean) { showUsage = v; prefs.showUsage = v }

    var showDock by mutableStateOf(prefs.showDock); private set
    fun chooseShowDock(v: Boolean) { showDock = v; prefs.showDock = v }

    var dim by mutableIntStateOf(prefs.dim); private set
    fun chooseDim(v: Int) { dim = v; prefs.dim = v }
    var swipeDown by mutableIntStateOf(prefs.swipeDown); private set
    fun chooseSwipeDown(v: Int) { swipeDown = v; prefs.swipeDown = v }

    var locked by mutableStateOf(prefs.locked); private set
    fun chooseLocked(v: Boolean) { locked = v; prefs.locked = v }

    private fun reload() {
        autoKeyboard = prefs.autoKeyboard; autoLaunch = prefs.autoLaunch; showSearch = prefs.showSearch
        showDock = prefs.showDock; lockHidden = prefs.lockHidden; showUsage = prefs.showUsage; themedIcons = prefs.themedIcons; showContacts = prefs.showContacts; pins = prefs.pins; hiddenUnlocked = false
        dim = prefs.dim; swipeDown = prefs.swipeDown
        twoSwipeUp = prefs.twoSwipeUp; twoSwipeDown = prefs.twoSwipeDown; iconSwipe = prefs.iconSwipe; webSuggest = prefs.webSuggest
        iconPack = prefs.iconPack; applyIconPack()
        glassStyle = prefs.glassStyle; glassLevel = prefs.glassLevel; liquidMotion = prefs.liquidMotion
        biometric = prefs.biometric; youIcons = prefs.youIcons
        saveHistory = prefs.saveHistory; searchHistory = prefs.searchHistory
        locked = prefs.locked; iconSize = prefs.iconSize; showClock = prefs.showClock; showGreeting = prefs.showGreeting
        design = prefs.design.takeIf { designById(it) != null } ?: ""; accent = prefs.accent; theme = prefs.theme; columns = prefs.columns; showLabels = prefs.showLabels
        favorites = prefs.favorites; dock = prefs.dock; hidden = prefs.hidden; recents = prefs.recents
        focus = prefs.focus; focusOn = prefs.focusOn; focusSchedule = prefs.focusSchedule; focusFrom = prefs.focusFrom; focusTo = prefs.focusTo; doubleTap = prefs.doubleTap; favRows = prefs.favRows; sortByUse = prefs.sortByUse; showRecents = prefs.showRecents; uses = prefs.uses; folders = prefs.folders; wallpaper = prefs.wallpaper; iconShape = prefs.iconShape; zestCard = prefs.zestCard
        refresh()
    }

    var folders by mutableStateOf(prefs.folders); private set
    var openFolder by mutableStateOf<String?>(null)
    /** مكان أيقونة الفولدر على الشاشة (إحداثيات الشاشة) وقت الفتح، عشان اللوحة تتكبّر منها. */
    var openFolderOrigin by mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)

    private fun saveFolders(l: List<Folder>) { folders = l; prefs.folders = l }
    fun putInFolder(name: String, key: String) = saveFolders(addToFolder(folders, name, key))
    fun takeFromFolder(key: String) = saveFolders(removeFromFolders(folders) { it == key })
    /** false لو الاسم فاضي أو مكرر. */
    fun renameFolder(old: String, new: String): Boolean {
        val l = renameInFolders(folders, old, new) ?: return false
        saveFolders(l)
        openFolder = cleanFolderName(new)
        return true
    }
    fun deleteFolder(name: String) { saveFolders(folders.filterNot { it.name == name }); openFolder = null }

    private fun forget(pkg: String) {
        saveFolders(removeFromFolders(folders) { it.startsWith("$pkg/") })
        favorites = favorites.withoutPackage(pkg); prefs.favorites = favorites
        dock = dock.withoutPackage(pkg); prefs.dock = dock
        hidden = hidden.withoutPackage(pkg); prefs.hidden = hidden
        recents = recents.withoutPackage(pkg); prefs.recents = recents
        focus = focus.withoutPackage(pkg); prefs.focus = focus
        uses = uses.withoutPackage(pkg); prefs.uses = uses
        pins = pinsWithout(pins, pkg); prefs.pins = pins
        prefs.names = prefs.names.withoutPackage(pkg)
    }

    /** false لو الرئيسية مليانة (صفين). */
    fun toggleFavorite(key: String): Boolean {
        if (key !in favorites && favorites.count { byKey(it) != null } >= homeCols * favRows) return false
        favorites = toggled(favorites, key); prefs.favorites = favorites
        return true
    }

    var zestCard by mutableStateOf(prefs.zestCard); private set
    fun showZestCard(v: Boolean) { zestCard = v; prefs.zestCard = v }

    /** false لو الدوك مليان. */
    fun toggleDock(key: String): Boolean {
        // بنعد المتثبت بس، عشان المفاتيح القديمة ما تملاش الدوك
        if (key !in dock && dock.count { byKey(it) != null } >= DOCK_MAX) return false
        val n = toggled(dock, key)
        dock = n; prefs.dock = n
        return true
    }

    fun toggleHidden(key: String) {
        hidden = toggled(hidden, key)
        prefs.hidden = hidden
        // التطبيق المخفي يتشال من الرئيسية والدوك كمان
        if (key in hidden) {
            favorites = favorites - key; prefs.favorites = favorites
            dock = dock - key; prefs.dock = dock
        }
    }

    fun updateWallpaper(v: Boolean) { wallpaper = v; prefs.wallpaper = v }
    fun updateIconShape(v: Int) { iconShape = v; prefs.iconShape = v }

    var uses by mutableStateOf(prefs.uses); private set

    fun recordLaunch(key: String) { uses = uses + (key to (uses[key] ?: 0) + 1); prefs.uses = uses; recents = pushRecent(recents, key); prefs.recents = recents }

    fun updateAccent(v: String) { clearDesign(); accent = v; prefs.accent = v }
    fun updateTheme(v: Int) { clearDesign(); theme = v; prefs.theme = v }
    fun updateColumns(v: Int) { columns = v; prefs.columns = v }
    fun updateShowLabels(v: Boolean) { showLabels = v; prefs.showLabels = v }
}

/** تطبيقات Zest اللي بتظهر في كارت Zest لو متثبتة. */
val ZEST_PACKAGES = listOf("com.projectzest.files", "com.projectzest.log")
