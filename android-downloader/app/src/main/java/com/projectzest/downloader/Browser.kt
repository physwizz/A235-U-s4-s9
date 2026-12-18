package com.projectzest.downloader

import android.graphics.Bitmap
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URI
import java.net.URLEncoder

/** منطق المتصفّح المدمج (بدون أي اعتماد على أندرويد عشان يتختبر). */
object BrowserLogic {
    fun desktopUa(ua: String): String =
        ua.replace(Regex("""\(Linux; Android[^)]*\)"""), "(X11; Linux x86_64)").replace(" Mobile", "")

    const val HOME = "https://m.youtube.com"
    private const val SEARCH = "https://www.google.com/search?q="

    /** اللي المستخدم كتبه في شريط العنوان → لينك: لينك كامل، أو دومين، أو بحث. */
    fun normalize(input: String?): String? {
        val t = input?.trim().orEmpty()
        if (t.isEmpty()) return null
        if (t.startsWith("http://", true) || t.startsWith("https://", true)) return t
        if (!t.contains(' ') && t.contains('.') && !t.startsWith(".") && !t.endsWith(".")) return "https://$t"
        return SEARCH + URLEncoder.encode(t, "UTF-8")
    }

    fun isWeb(url: String?): Boolean =
        url != null && (url.startsWith("http://", true) || url.startsWith("https://", true))

    private fun hostOf(url: String): String? = try {
        URI(url).host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("music.")
    } catch (_: Exception) { null }

    private fun pathOf(url: String): String = try { URI(url).rawPath.orEmpty() } catch (_: Exception) { "" }
    private fun queryOf(url: String): String = try { URI(url).rawQuery.orEmpty() } catch (_: Exception) { "" }

    /** هل الصفحة دي فيها فيديو/أغنية معروفة نعرض لها زر التحميل العايم؟ */
    fun canDownload(url: String?): Boolean {
        if (!isWeb(url)) return false
        val u = url!!
        val host = hostOf(u) ?: return false
        val path = pathOf(u)
        val segs = path.split('/').filter { it.isNotEmpty() }
        return when {
            host == "youtu.be" -> segs.isNotEmpty()
            host == "youtube.com" -> path == "/watch" && "v=" in queryOf(u) ||
                segs.firstOrNull() in setOf("shorts", "live", "embed") && segs.size >= 2 ||
                path == "/playlist" && "list=" in queryOf(u)
            host == "tiktok.com" || host.endsWith(".tiktok.com") -> "video" in segs || host.startsWith("vm.") || host.startsWith("vt.")
            host == "instagram.com" -> segs.firstOrNull() in setOf("reel", "reels", "p", "tv") && segs.size >= 2
            host == "facebook.com" || host == "fb.watch" ->
                host == "fb.watch" || "videos" in segs || "reel" in segs || path == "/watch" && "v=" in queryOf(u)
            host == "twitter.com" || host == "x.com" -> "status" in segs
            host == "vimeo.com" -> segs.lastOrNull()?.all { it.isDigit() } == true
            host == "dailymotion.com" -> segs.firstOrNull() == "video"
            host == "soundcloud.com" -> segs.size >= 2 && segs.first() !in setOf("you", "search", "discover", "stream", "upload")
            else -> false
        }
    }

    /** عنوان قصير يتعرض في الشريط (من غير http وwww). */
    fun display(url: String?): String =
        url.orEmpty().removePrefix("https://").removePrefix("http://").removePrefix("www.")

    /** لو العنوان هو نفس اللينك (أو فاضي) بنعرض اسم مفهوم بدل تكرار اللينك. */
    fun niceTitle(title: String?, url: String?): String {
        val d = display(url)
        val t = title.orEmpty().trim()
        if (t.isNotEmpty() && t != d && t != url && !t.startsWith("m.") && !t.startsWith("www.")) return t
        val host = hostOf(url.orEmpty())?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        val site = when {
            host.endsWith("youtube.com") || host == "youtu.be" -> "YouTube"
            host.isNotEmpty() -> host
            else -> return d
        }
        return when {
            pathOf(url.orEmpty()).startsWith("/shorts/") -> "$site Short"
            pathOf(url.orEmpty()).startsWith("/watch") -> "$site video"
            else -> site
        }
    }
}

@Composable
fun BrowserTab(vm: MainViewModel, onDownload: () -> Unit, onGoTab: (Int) -> Unit = {}) {
    val tabsModel = vm.browserTabs
    val context = androidx.compose.ui.platform.LocalContext.current
    // المفضلة في إعدادات التطبيق (بتدخل النسخة الاحتياطية)، والسجل في ملف لوحده (مبيدخلهاش)
    val markPrefs = remember { context.getSharedPreferences("app", 0) }
    val webPrefs = remember { context.getSharedPreferences("web", 0) }
    var home by remember { mutableStateOf(markPrefs.getString("homePage", null) ?: BrowserLogic.HOME) }
    remember { tabsModel.ensure(home == BrowserLogic.HOME) }
    val first = tabsModel.tabs[tabsModel.active]

    var current by remember { mutableStateOf(first.url) }
    var addr by remember { mutableStateOf(if (first.start) "" else BrowserLogic.display(first.url)) }
    var progress by remember { mutableStateOf(0) }
    var canBack by remember { mutableStateOf(false) }
    var canForward by remember { mutableStateOf(false) }
    val holder = remember { arrayOfNulls<WebView>(1) }
    // WebView اتبدّل بسبب تغيير الوضع الخاص (بروفايل مختلف): بنفكّه بعد ما الجديد ياخد مكانه
    val retired = remember { mutableListOf<WebView>() }
    val swipeHolder = remember { arrayOfNulls<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(1) }
    var finding by remember { mutableStateOf(false) }
    var findText by remember { mutableStateOf("") }
    var findCount by remember { mutableStateOf(0) }
    var findIndex by remember { mutableStateOf(0) }
    val pageBg = MaterialTheme.colorScheme.background.toArgb()
    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val surfaceArgb = MaterialTheme.colorScheme.surface.toArgb()
    var marks by remember { mutableStateOf(WebListLogic.decode(markPrefs.getString("bookmarks", null))) }
    var history by remember { mutableStateOf(HistoryClean.tidy(WebListLogic.decode(webPrefs.getString("history", null)))) }
    var adBlock by remember { mutableStateOf(markPrefs.getBoolean("adblock", true)) }
    var blocked by remember { mutableStateOf(0) }
    var panel by remember { mutableStateOf(0) } // 0 = مقفول، 1 = المفضلة، 2 = السجل
    var showTabs by remember { mutableStateOf(false) }
    var showPrivateInfo by remember { mutableStateOf(false) }
    var showLockOff by remember { mutableStateOf(false) }
    var askPin by remember { mutableStateOf(false) }
    var lockHistory by remember { mutableStateOf(markPrefs.getBoolean("lockHistory", false)) }
    var histDays by remember { mutableStateOf(markPrefs.getInt("historyDays", 0)) }
    var autoDl by remember { mutableStateOf(markPrefs.getBoolean("autoDownload", false)) }
    var detected by remember { mutableStateOf<String?>(null) }   // رابط ميديا مباشر لقيناه في الصفحة
    var pageHasVideo by remember { mutableStateOf(false) }        // الصفحة فيها فيديو (من غير رابط مباشر)
    val priv = tabsModel.isPrivate
    val histLocked = lockHistory && vm.lockEnabled && !tabsModel.historyUnlocked
    val videoHere = BrowserLogic.canDownload(current) || (BrowserLogic.isWeb(current) && (detected != null || pageHasVideo))
    // المواقع المعروفة: لينك الصفحة. غيرها: رابط الميديا اللي لقيناه (لو فيه) وإلا لينك الصفحة
    val dlTarget = if (BrowserLogic.canDownload(current)) current else (detected ?: current)

    fun saveMarks(l: List<WebEntry>) { marks = l; markPrefs.edit().putString("bookmarks", WebListLogic.encode(l)).apply() }
    fun saveHistory(l: List<WebEntry>) { history = l; webPrefs.edit().putString("history", WebListLogic.encode(l)).apply() }
    fun closeFind() { finding = false; findText = ""; findCount = 0; holder[0]?.clearMatches() }

    // صفحة البداية (المفضلة والسجل). لو المستخدم محدّد صفحة رئيسية بنفتحها هي بدل كده
    var start by remember { mutableStateOf(first.start) }
    fun setStart(v: Boolean) { start = v; tabsModel.update(tabsModel.active) { it.copy(start = v) } }
    fun open(u: String) { setStart(false); holder[0]?.loadUrl(u) }
    fun go(text: String) {
        BrowserLogic.normalize(text)?.let { open(it) }
    }
    fun showStart() { closeFind(); setStart(true); addr = "" }
    LaunchedEffect(start, priv) { if (start) holder[0]?.onPause() else holder[0]?.onResume() }
    // بنبعت مع التحميل الـ Referer والـ User-Agent والكوكيز بتاعة الصفحة (للمواقع غير المعروفة بس)
    fun registerHeaders(u: String, page: String?) {
        if (page == null || !BrowserLogic.isWeb(page) || BrowserLogic.canDownload(page)) return
        val ua = holder[0]?.settings?.userAgentString
        for (target in listOf(u, page).distinct()) {
            val h = LinkedHashMap<String, String>()
            h["Referer"] = page
            if (!ua.isNullOrBlank()) h["User-Agent"] = ua
            // في الوضع الخاص الكوكيز من البروفايل الخاص (أو مفيش)، مش من كوكيز التصفح العادي
            PrivateWeb.cookieHeader(tabsModel.isPrivate, target)?.let { h["Cookie"] = it }
            WebHeaders.register(target, h)
        }
    }
    fun send(u: String) { registerHeaders(u, current); vm.downloadFromBrowser(u); onDownload() }

    // السجل: من غير تتبّع ولا إعلانات، ومبيتسجّلش في الوضع الخاص
    fun record(url: String) {
        if (tabsModel.isPrivate || !HistoryClean.shouldRecord(url)) return
        val u = HistoryClean.stripTracking(url)
        saveHistory(WebListLogic.add(history, u, BrowserLogic.display(u), WebListLogic.MAX_HISTORY, System.currentTimeMillis()))
    }
    fun recordTitle(url: String, title: String?) {
        if (tabsModel.isPrivate || title.isNullOrBlank() || !HistoryClean.shouldRecord(url)) return
        val key = HistoryClean.stripTracking(url)
        saveHistory(
            when {
                HistoryClean.isJunkTitle(title) -> WebListLogic.remove(history, key)
                history.none { it.url == key } -> WebListLogic.add(history, key, title, WebListLogic.MAX_HISTORY, System.currentTimeMillis())
                else -> WebListLogic.retitle(history, key, title)
            },
        )
    }
    LaunchedEffect(histDays) { if (histDays > 0) saveHistory(HistoryAutoClear.prune(history, histDays, System.currentTimeMillis())) }

    // كشف فيديو في أي صفحة (JS بيدوّر على عنصر video)
    fun probeVideo(w: WebView) {
        w.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(!v)return '';var s=v.currentSrc||v.src||'';return s.indexOf('http')===0?s:'blob';})()",
        ) { r ->
            val v = r?.trim('"')?.replace("\\/", "/").orEmpty()
            if (v == "blob") pageHasVideo = true
            else if (v.startsWith("http") && !AdBlockLogic.isAdUrl(v)) detected = v
        }
    }

    // تحميل تلقائي: لما الفيديو يظهر ويثبت 3 ثواني، مرة واحدة لكل صفحة (ومش في الوضع الخاص)
    LaunchedEffect(dlTarget, videoHere, autoDl, start) {
        if (!autoDl || !videoHere || start || tabsModel.isPrivate) return@LaunchedEffect
        val t = dlTarget ?: return@LaunchedEffect
        kotlinx.coroutines.delay(3000)
        val key = HistoryClean.stripTracking(current ?: t)
        if (tabsModel.autoSent.size > 200) tabsModel.autoSent.clear()
        if (tabsModel.autoSent.add(key)) { registerHeaders(t, current); vm.autoDownloadFromBrowser(t) }
    }

    // ---------- التبويبات ----------
    // بنحفظ حالة التبويب الحالي (الصفحة + سجل الرجوع) عشان نرجّعها لما نرجع له
    fun snapshot() {
        val w = holder[0] ?: return
        val b = Bundle()
        w.saveState(b)
        val st = start
        tabsModel.update(tabsModel.active) {
            it.copy(
                url = w.url?.takeIf { u -> BrowserLogic.isWeb(u) } ?: it.url,
                title = w.title?.takeIf { t -> t.isNotBlank() } ?: it.title,
                state = b, start = st,
            )
        }
    }
    fun applyActive() {
        val w = holder[0] ?: return
        val t = tabsModel.tabs[tabsModel.active]
        closeFind()
        start = t.start
        current = t.url
        addr = if (t.start) "" else BrowserLogic.display(t.url)
        progress = 0; detected = null; pageHasVideo = false
        val saved = t.state
        if (saved != null) w.restoreState(saved)
        else {
            w.loadUrl("about:blank"); w.clearHistory()
            if (!t.start && t.url != null) w.loadUrl(t.url)
        }
        canBack = w.canGoBack(); canForward = w.canGoForward()
    }
    fun switchTo(i: Int) {
        if (i == tabsModel.active || i !in tabsModel.tabs.indices) return
        snapshot(); tabsModel.active = i; applyActive()
    }
    fun newTab() {
        if (tabsModel.tabs.size >= TabLogic.MAX_TABS) return
        snapshot(); tabsModel.tabs.add(tabsModel.blank(true)); tabsModel.active = tabsModel.tabs.lastIndex; applyActive()
    }
    fun closeTab(i: Int) {
        if (i !in tabsModel.tabs.indices) return
        if (tabsModel.tabs.size <= 1) {
            tabsModel.tabs[0] = tabsModel.blank(true); tabsModel.active = 0; applyActive(); return
        }
        val wasActive = i == tabsModel.active
        val newActive = TabLogic.activeAfterClose(tabsModel.active, i, tabsModel.tabs.size)
        tabsModel.tabs.removeAt(i)
        tabsModel.active = newActive
        if (wasActive) applyActive()
    }

    // ---------- الوضع الخاص ----------
    fun setPrivate(on: Boolean) {
        if (on == tabsModel.isPrivate) return
        // حالة التبويب الحالي قبل ما الـ WebView يتبدّل (الخاص ليه بروفايل لوحده، فبيتعمل WebView جديد)
        snapshot()
        if (!on) {
            // بنمسح بيانات الجلسة الخاصة بس (البروفايل المنفصل). كوكيز وتسجيلات الدخول العادية مبتتلمسش،
            // وعلى الأجهزة اللي مفيهاش بروفايل منفصل مفيش حاجة اتخزّنت أصلًا (الكوكيز مقفولة في الخاص)
            PrivateWeb.wipe()
            for (idx in tabsModel.tabs.indices) tabsModel.update(idx) { it.copy(state = null) }
            canBack = false; canForward = false
        }
        holder[0]?.let { old ->
            old.stopLoading(); old.onPause(); retired.add(old)
            if (!on) { old.clearCache(true); old.clearHistory(); old.clearFormData() } // الـ WebView القديم كان الخاص
        }
        tabsModel.isPrivate = on // key(priv) تحت بيبني WebView جديد على البروفايل المناسب
    }

    // المهلة عشان منحلّلش كل فيديو بيعدّي عليه المستخدم بسرعة
    LaunchedEffect(current, start) {
        if (!start && !tabsModel.isPrivate) {
            kotlinx.coroutines.delay(1500)
            Prefetch.run(context.applicationContext, current)
        }
    }

    BackHandler(enabled = canBack && !start) { holder[0]?.goBack() }
    BackHandler(enabled = finding) { closeFind() }

    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.let { w ->
                snapshot()
                w.stopLoading()
                w.destroy()
            }
            holder[0] = null
        }
    }

    val layout = vm.browserLayout
    val overlay = layout != BrowserLayout.THEMED
    val barsShown = layout != BrowserLayout.IMMERSIVE || ImmersiveBars.visible || start || finding
    val fabBottom by androidx.compose.animation.core.animateDpAsState(
        when { layout == BrowserLayout.THEMED -> 16.dp; layout == BrowserLayout.BOTTOM -> 92.dp; barsShown -> 100.dp; else -> 16.dp },
        label = "fab",
    )
    val barsP by androidx.compose.animation.core.animateFloatAsState(if (barsShown) 1f else 0f, label = "bars")
    var headerH by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val sch = MaterialTheme.colorScheme
    LaunchedEffect(start, layout) { if (start || layout != BrowserLayout.THEMED) ImmersiveBars.pageColor = null }
    val chromeBg: Color? = if (layout == BrowserLayout.THEMED && !start) ImmersiveBars.pageColor else null
    val barScheme = if (chromeBg == null || (chromeBg.luminance() < 0.5f) == (sch.background.luminance() < 0.5f)) sch
        else if (chromeBg.luminance() < 0.5f) androidx.compose.material3.darkColorScheme(primary = sch.primary)
        else androidx.compose.material3.lightColorScheme(primary = sch.primary)
    val glass = sch.surfaceContainerHigh.copy(alpha = 0.96f)
    Box(Modifier.fillMaxSize()) {
    Column(
        when (layout) {
            BrowserLayout.THEMED -> Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .onSizeChanged { headerH = it.height }.background(chromeBg ?: Color.Transparent)
            BrowserLayout.BOTTOM -> Modifier.align(Alignment.BottomCenter).zIndex(1f)
                .onSizeChanged { headerH = it.height }.navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(30.dp)).background(glass)
            else -> Modifier.align(Alignment.TopCenter).zIndex(1f)
                .onSizeChanged { headerH = it.height }
                .graphicsLayer { translationY = -size.height * (1f - barsP); alpha = barsP }
                .statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(30.dp)).background(glass)
        },
    ) {
    MaterialTheme(colorScheme = barScheme) { androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides barScheme.onBackground) {
        if (start && layout != BrowserLayout.BOTTOM) Text(
            stringResource(R.string.tab_browser), Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        )
        if (priv) Text(
            stringResource(R.string.browser_private_tag), Modifier.padding(start = 16.dp, top = if (start) 0.dp else 6.dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!start) {
                IconButton(onClick = { holder[0]?.goBack() }, enabled = canBack) {
                    Icon(Icons.Rounded.ArrowBack, stringResource(R.string.browser_back))
                }
                IconButton(onClick = { holder[0]?.goForward() }, enabled = canForward) {
                    Icon(Icons.Rounded.ArrowForward, stringResource(R.string.browser_forward))
                }
            }
            OutlinedTextField(
                value = addr, onValueChange = { addr = it },
                modifier = Modifier.weight(1f).padding(start = if (start) 12.dp else 0.dp), singleLine = true,
                shape = RoundedCornerShape(28.dp),
                placeholder = { Text(stringResource(R.string.browser_hint)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
                keyboardActions = KeyboardActions(onGo = { go(addr) }),
            )
            // عدّاد التبويبات
            IconButton(onClick = { snapshot(); showTabs = true }) {
                Box(
                    Modifier.size(24.dp).border(2.dp, LocalContentColor.current, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) { Text("${tabsModel.tabs.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.browser_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    PlaylistLogic.listUrl(current)?.let { pl ->
                        DropdownMenuItem(text = { Text(stringResource(R.string.playlist_offer)) }, onClick = { menu = false; send(pl) })
                    }
                    if (layout == BrowserLayout.BOTTOM) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.tab_downloads)) }, onClick = { menu = false; onGoTab(2) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.tab_settings)) }, onClick = { menu = false; onGoTab(3) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.tab_new)) }, onClick = { menu = false; onGoTab(0) })
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.browser_new_tab)) }, enabled = tabsModel.tabs.size < TabLogic.MAX_TABS, onClick = { menu = false; newTab() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.browser_reload)) }, onClick = { menu = false; holder[0]?.reload() })
                    val page = current?.takeIf { !start && BrowserLogic.isWeb(it) }
                    val marked = marks.any { it.url == page }
                    DropdownMenuItem(
                        text = { Text(stringResource(if (marked) R.string.bookmark_remove else R.string.bookmark_add)) },
                        enabled = page != null,
                        onClick = {
                            menu = false
                            if (page != null) saveMarks(
                                if (marked) WebListLogic.remove(marks, page)
                                else WebListLogic.add(marks, page, holder[0]?.title?.takeIf { it.isNotBlank() } ?: BrowserLogic.display(page), WebListLogic.MAX_MARKS),
                            )
                        },
                    )
                    DropdownMenuItem(text = { Text(stringResource(R.string.home_open)) }, onClick = { menu = false; if (home == BrowserLogic.HOME) showStart() else open(home) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.home_set)) }, enabled = page != null, onClick = {
                        menu = false
                        if (page != null) { home = page; markPrefs.edit().putString("homePage", page).apply() }
                    })
                    if (home != BrowserLogic.HOME) DropdownMenuItem(text = { Text(stringResource(R.string.home_reset)) }, onClick = {
                        menu = false; home = BrowserLogic.HOME; markPrefs.edit().remove("homePage").apply()
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.bookmarks)) }, onClick = { menu = false; panel = 1 })
                    DropdownMenuItem(text = { Text(stringResource(R.string.history)) }, onClick = { menu = false; panel = 2 })
                    DropdownMenuItem(text = { Text(stringResource(R.string.browser_find)) }, enabled = !start, onClick = { menu = false; finding = true })
                    DropdownMenuItem(
                        text = { Text((if (adBlock) "✓ " else "") + stringResource(R.string.browser_adblock) + if (adBlock && blocked > 0) " ($blocked)" else "") },
                        onClick = {
                            menu = false
                            adBlock = !adBlock
                            blocked = 0
                            markPrefs.edit().putBoolean("adblock", adBlock).apply()
                            holder[0]?.reload()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text((if (vm.desktopSite) "✓ " else "") + stringResource(R.string.browser_desktop)) },
                        onClick = {
                            menu = false
                            vm.desktopSite = !vm.desktopSite
                            holder[0]?.let { it.applyDesktop(vm.desktopSite); it.reload() }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text((if (priv) "✓ " else "") + stringResource(R.string.browser_private)) },
                        onClick = { menu = false; if (priv) setPrivate(false) else showPrivateInfo = true },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                (if (lockHistory && vm.lockEnabled) "✓ " else "") + stringResource(R.string.browser_lock_history) +
                                    if (!vm.lockEnabled) " · " + stringResource(R.string.browser_lock_need) else "",
                            )
                        },
                        enabled = vm.lockEnabled,
                        onClick = {
                            menu = false
                            if (lockHistory) showLockOff = true
                            else { lockHistory = true; tabsModel.historyUnlocked = true; markPrefs.edit().putBoolean("lockHistory", true).apply() }
                        },
                    )
                    val autoLabel = when (histDays) {
                        0 -> stringResource(R.string.auto_off)
                        1 -> stringResource(R.string.auto_day)
                        else -> stringResource(R.string.auto_days, histDays)
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_auto, autoLabel)) },
                        onClick = {
                            menu = false
                            histDays = HistoryAutoClear.next(histDays)
                            markPrefs.edit().putInt("historyDays", histDays).apply()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text((if (autoDl) "✓ " else "") + stringResource(R.string.browser_auto_dl)) },
                        onClick = { menu = false; autoDl = !autoDl; markPrefs.edit().putBoolean("autoDownload", autoDl).apply() },
                    )
                }
            }
            // أي صفحة ويب (حتى لو مش معروفة) تتبعت لتبويب التحميل
            if (!start) IconButton(onClick = { current?.takeIf { BrowserLogic.isWeb(it) }?.let { send(it) } }, enabled = BrowserLogic.isWeb(current)) {
                Icon(Icons.Rounded.Send, stringResource(R.string.browser_send))
            }
        }
        if (panel == 2 && histLocked) {
            HistoryUnlockDialog(vm, onUnlocked = { }, onCancel = { panel = 0 })
        } else if (panel != 0) {
            val list = if (panel == 1) marks else history
            AlertDialog(
                onDismissRequest = { panel = 0 },
                title = { Text(stringResource(if (panel == 1) R.string.bookmarks else R.string.history)) },
                text = {
                    if (list.isEmpty()) Text(stringResource(R.string.list_empty))
                    else LazyColumn {
                        items(list, key = { it.url }) { e ->
                            Row(Modifier.fillMaxWidth().clickable { panel = 0; open(e.url) }, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                    Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(BrowserLogic.display(e.url), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = {
                                    if (panel == 1) saveMarks(WebListLogic.remove(marks, e.url)) else saveHistory(WebListLogic.remove(history, e.url))
                                }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove)) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { panel = 0 }) { Text(stringResource(R.string.close)) } },
                dismissButton = {
                    if (panel == 2 && history.isNotEmpty()) TextButton(onClick = { saveHistory(emptyList()) }) { Text(stringResource(R.string.history_clear)) }
                },
            )
        }
        if (askPin) HistoryUnlockDialog(vm, onUnlocked = { askPin = false }, onCancel = { askPin = false })
        if (showLockOff) PinCheckDialog(
            title = R.string.browser_lock_off_title,
            onConfirm = { pin ->
                val ok = vm.checkPin(pin)
                if (ok) { lockHistory = false; showLockOff = false; markPrefs.edit().putBoolean("lockHistory", false).apply() }
                ok
            },
            onDismiss = { showLockOff = false },
        )
        if (showPrivateInfo) AlertDialog(
            onDismissRequest = { showPrivateInfo = false },
            title = { Text(stringResource(R.string.browser_private)) },
            text = { Text(stringResource(PrivateWeb.infoRes())) },
            confirmButton = { TextButton(onClick = { showPrivateInfo = false; setPrivate(true) }) { Text(stringResource(R.string.private_start)) } },
            dismissButton = { TextButton(onClick = { showPrivateInfo = false }) { Text(stringResource(R.string.cancel)) } },
        )
        if (showTabs) AlertDialog(
            onDismissRequest = { showTabs = false },
            title = { Text(stringResource(R.string.browser_tabs)) },
            text = {
                LazyColumn {
                    itemsIndexed(tabsModel.tabs, key = { _, t -> t.id }) { i, t ->
                        val label = (if (t.url != null) BrowserLogic.niceTitle(t.title, t.url) else "").ifBlank { stringResource(R.string.browser_tab_blank) }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (i == tabsModel.active) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable { showTabs = false; switchTo(i) }.padding(start = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (t.url != null) SiteIcon(t.url, 22.dp)
                            Column(Modifier.weight(1f).padding(vertical = 8.dp, horizontal = if (t.url != null) 10.dp else 0.dp)) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (t.url != null) Text(BrowserLogic.display(t.url), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { val wasOnly = tabsModel.tabs.size <= 1; closeTab(i); if (wasOnly) showTabs = false }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.remove))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTabs = false; newTab() }, enabled = tabsModel.tabs.size < TabLogic.MAX_TABS) { Text(stringResource(R.string.browser_new_tab)) }
            },
            dismissButton = { TextButton(onClick = { showTabs = false }) { Text(stringResource(R.string.close)) } },
        )
        if (finding) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = findText,
                onValueChange = { findText = it; if (it.isEmpty()) { findCount = 0; holder[0]?.clearMatches() } else holder[0]?.findAllAsync(it) },
                modifier = Modifier.weight(1f), singleLine = true,
                placeholder = { Text(stringResource(R.string.browser_find)) },
                suffix = { if (findText.isNotEmpty()) Text(if (findCount == 0) "0/0" else "${findIndex + 1}/$findCount") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { holder[0]?.findNext(true) }),
            )
            IconButton(onClick = { holder[0]?.findNext(false) }, enabled = findCount > 0) {
                Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.find_prev))
            }
            IconButton(onClick = { holder[0]?.findNext(true) }, enabled = findCount > 0) {
                Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.find_next))
            }
            IconButton(onClick = { closeFind() }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
        }
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())

    } }
    }
        val insetTop = with(density) { headerH.toDp() }
        val insetBottom = with(density) { ImmersiveBars.dockH.toDp() }
        // الصفحة بتبدأ تحت البار العلوي وتنتهي فوق الدوك (الجليد بيبقى فوقها مش على محتواها)
        val webInset = when (layout) {
            BrowserLayout.THEMED -> Modifier.padding(top = insetTop)
            BrowserLayout.GLASS -> Modifier.padding(top = insetTop + 6.dp, bottom = insetBottom)
            BrowserLayout.BOTTOM -> Modifier.statusBarsPadding().padding(bottom = insetTop + 6.dp)
            else -> Modifier
        }
        Box(Modifier.fillMaxSize().then(if (start) Modifier else webInset).clipToBounds()) {
            androidx.compose.runtime.key(priv) { AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val web = WebView(ctx).apply {
                        // لازم أول حاجة بعد الإنشاء: بيربط الـ WebView بالبروفايل الخاص (أو العادي) قبل أي تحميل
                        val iso = PrivateWeb.attach(this, tabsModel.isPrivate)
                        setOnScrollChangeListener { _, _, y, _, oldY -> ImmersiveBars.onScroll(y, oldY) }
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        setBackgroundColor(pageBg)
                        setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                        clipToOutline = true
                        settings.javaScriptEnabled = true
                        settings.cacheMode = if (tabsModel.isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                        if (vm.desktopSite) applyDesktop(true)
                        settings.domStorageEnabled = PrivateModeLogic.domStorageEnabled(iso)
                        settings.mediaPlaybackRequiresUserGesture = true
                        settings.setSupportMultipleWindows(true)
                        setFindListener { active, count, _ -> findIndex = active; findCount = count }
                        val cm = PrivateWeb.cookieManagerFor(iso)
                        if (cm != null) {
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                        } else {
                            // عزل بالتعطيل (جهاز من غير بروفايل منفصل): الكوكيز مقفولة طول الوضع الخاص
                            CookieManager.getInstance().setAcceptCookie(false)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                                if (newProgress >= 100) swipeHolder[0]?.isRefreshing = false
                            }
                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                val u = view?.url ?: return
                                recordTitle(u, title)
                            }
                            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                                if (tabsModel.isPrivate || icon == null) return
                                Favicons.save(context, view?.url, icon)
                            }
                            // نوافذ البوب-أب: من غير ضغطة المستخدم بتتمنع، ومعاها بتتحمّل في نفس الصفحة
                            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                                val main = view ?: return false
                                val msg = resultMsg ?: return false
                                if (adBlock && !isUserGesture) { blocked++; return false }
                                val temp = WebView(main.context)
                                PrivateWeb.attach(temp, tabsModel.isPrivate)
                                temp.webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(v: WebView?, r: WebResourceRequest?): Boolean {
                                        val u = r?.url?.toString()
                                        if (BrowserLogic.isWeb(u) && !(adBlock && AdBlockLogic.isAdUrl(u))) main.post { main.loadUrl(u!!) }
                                        else if (adBlock) blocked++
                                        v?.post { v.destroy() }
                                        return true
                                    }
                                }
                                (msg.obj as? WebView.WebViewTransport)?.webView = temp
                                msg.sendToTarget()
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            // يوتيوب بيغيّر العنوان من غير تحميل صفحة جديدة، فبنتابعه من هنا
                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                current = url
                                if (BrowserLogic.isWeb(url)) addr = BrowserLogic.display(url)
                                canBack = view?.canGoBack() == true
                                canForward = view?.canGoForward() == true
                                if (!isReload && url != null) record(url)
                            }
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (BrowserLogic.isWeb(url)) { current = url; addr = BrowserLogic.display(url) }
                                detected = null; pageHasVideo = false
                            }
                            override fun onPageFinished(view: WebView?, url: String?) {
                                swipeHolder[0]?.isRefreshing = false
                                val w = view ?: return
                                probeVideo(w)
                                w.postDelayed({ if (holder[0] === w) probeVideo(w) }, 2500)
                                if (vm.browserLayout == BrowserLayout.THEMED) {
                                    PageColor.sample(w)
                                    w.postDelayed({ if (holder[0] === w) PageColor.sample(w) }, 1500)
                                }
                            }
                            // روابط intent:// وmarket:// ... بنمنعها عشان التطبيق ما يتقفلش ويفتح تطبيق تاني
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val u = request?.url?.toString()
                                if (!BrowserLogic.isWeb(u)) return true
                                if (adBlock && request != null && AdBlockLogic.shouldBlock(u, request.isForMainFrame, request.hasGesture())) { blocked++; return true }
                                return false
                            }
                            // طلبات الإعلانات بنرجّعلها رد فاضي، وملفات الميديا بنسجّلها عشان زر التحميل
                            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): android.webkit.WebResourceResponse? {
                                val u = request?.url?.toString()
                                if (request != null && u != null && !request.isForMainFrame) {
                                    if (adBlock && AdBlockLogic.isAdUrl(u)) {
                                        blocked++
                                        return android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                                    }
                                    if (MediaDetectLogic.isMediaUrl(u)) view?.post { if (detected == null) detected = u }
                                }
                                return null
                            }
                        }
                        holder[0] = this
                        val t = tabsModel.tabs[tabsModel.active]
                        val saved = t.state
                        if (saved != null) restoreState(saved)
                        else if (!t.start) loadUrl(t.url ?: home)
                    }
                    // سحب لتحت للتحديث
                    androidx.swiperefreshlayout.widget.SwipeRefreshLayout(ctx).apply {
                        addView(web, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        setColorSchemeColors(primaryArgb)
                        setProgressBackgroundColorSchemeColor(surfaceArgb)
                        setOnRefreshListener { web.reload(); postDelayed({ isRefreshing = false }, 1500) }
                        swipeHolder[0] = this
                    }
                },
                update = { w -> w.visibility = if (start) android.view.View.INVISIBLE else android.view.View.VISIBLE },
            ) }
            if (start) Box(Modifier.fillMaxSize().then(when (layout) {
                BrowserLayout.THEMED -> Modifier
                BrowserLayout.BOTTOM -> Modifier.statusBarsPadding().padding(bottom = insetTop + 6.dp)
                else -> Modifier.padding(top = insetTop + 6.dp, bottom = insetBottom)
            })) {
                BrowserStart(
                marks = marks, history = history,
                historyLocked = histLocked, onUnlock = { askPin = true },
                onOpen = { open(it) },
                onRemove = { saveHistory(WebListLogic.remove(history, it)) },
            ) }
            else if (videoHere) {
                ExtendedFloatingActionButton(
                    onClick = { dlTarget?.let { send(it) } },
                    icon = { Icon(Icons.Rounded.Download, null) },
                    text = { Text(stringResource(R.string.browser_download)) },
                    modifier = Modifier.align(Alignment.BottomEnd).then(if (overlay) Modifier.navigationBarsPadding() else Modifier).padding(end = 16.dp, bottom = fabBottom),
                )
            } else if (SubscriptionLogic.isSubscribable(current)) {
                ExtendedFloatingActionButton(
                    onClick = { current?.let { vm.subscribe(it) } },
                    icon = { Icon(Icons.Rounded.Notifications, null) },
                    text = { Text(stringResource(R.string.subscribe_short)) },
                    modifier = Modifier.align(Alignment.BottomEnd).then(if (overlay) Modifier.navigationBarsPadding() else Modifier).padding(end = 16.dp, bottom = fabBottom),
                )
            }
        }
    }
}

/** بنقرا لون خلفية الصفحة (theme-color أو خلفية الـ body) عشان البارات تتلوّن بيه في التصميم C. */
private object PageColor {
    private const val JS = "(function(){var m=document.querySelector('meta[name=theme-color]');var c=m&&m.content;" +
        "if(!c||c.indexOf('var(')>=0){c=getComputedStyle(document.body).backgroundColor;" +
        "if(!c||c==='rgba(0, 0, 0, 0)')c=getComputedStyle(document.documentElement).backgroundColor}return c||''})()"
    private val RGB = Regex("""rgba?\(\s*(\d+)[,\s]+(\d+)[,\s]+(\d+)(?:[,\s/]+([\d.]+))?""")

    fun sample(w: WebView) {
        w.evaluateJavascript(JS) { raw -> ImmersiveBars.pageColor = parse(raw) }
    }

    fun parse(raw: String?): Color? {
        val t = raw?.trim()?.trim('"')?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
        RGB.find(t)?.let { m ->
            val a = m.groupValues[4].toFloatOrNull() ?: 1f
            if (a <= 0f) return null
            val (r, g, b) = m.groupValues.subList(1, 4).map { it.toInt().coerceIn(0, 255) }
            return Color(r, g, b)
        }
        return try { Color(android.graphics.Color.parseColor(t)).copy(alpha = 1f) } catch (_: Exception) { null }
    }
}

/** فتح قفل السجل: بصمة (لو متفعّلة في إعدادات القفل) ومعاها الـ PIN كبديل. */
@Composable
private fun HistoryUnlockDialog(vm: MainViewModel, onUnlocked: () -> Unit, onCancel: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val activity = ctx as? androidx.fragment.app.FragmentActivity
    val bio = remember { vm.biometricOn && activity != null && BiometricHelper.available(ctx) }
    val bioTitle = stringResource(R.string.biometric_title)
    val bioNegative = stringResource(R.string.biometric_use_pin)
    LaunchedEffect(Unit) {
        if (bio && activity != null) BiometricHelper.prompt(activity, bioTitle, bioNegative) {
            vm.browserTabs.historyUnlocked = true
            onUnlocked()
        }
    }
    PinCheckDialog(
        title = R.string.history_locked,
        onConfirm = { pin ->
            val ok = vm.checkPin(pin)
            if (ok) { vm.browserTabs.historyUnlocked = true; onUnlocked() }
            ok
        },
        onDismiss = onCancel,
    )
}

@Composable
private fun SiteIcon(url: String, size: Dp) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bmp = remember(url) { Favicons.load(ctx, url)?.asImageBitmap() }
    if (bmp != null) Image(bmp, null, Modifier.size(size).clip(RoundedCornerShape(6.dp)))
    else Icon(Icons.Rounded.Language, null, Modifier.size(size), tint = MaterialTheme.colorScheme.primary)
}

@Composable
private fun BrowserStart(
    marks: List<WebEntry>, history: List<WebEntry>,
    historyLocked: Boolean, onUnlock: () -> Unit,
    onOpen: (String) -> Unit, onRemove: (String) -> Unit,
) {
    // يوتيوب ثابت في الأول عشان الصفحة متبقاش فاضية
    val tiles = listOf(WebEntry(BrowserLogic.HOME, "YouTube")) + marks.filter { it.url != BrowserLogic.HOME }
    val groups = remember(history) { HistoryGroups.group(history.take(30), System.currentTimeMillis()) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(stringResource(R.string.bookmarks), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            items(tiles.chunked(3)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { e ->
                        Surface(
                            onClick = { onOpen(e.url) }, modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface,
                        ) {
                            Column(Modifier.padding(vertical = 16.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                SiteIcon(e.url, 28.dp)
                                Text(e.title, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (historyLocked) {
                item { Text(stringResource(R.string.history), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                item {
                    Surface(onClick = onUnlock, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(stringResource(R.string.history_locked), style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.history_unlock), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else if (history.isNotEmpty()) {
                groups.forEach { (bucket, list) ->
                    item {
                        Text(
                            stringResource(when (bucket) { 0 -> R.string.history_today; 1 -> R.string.history_yesterday; else -> R.string.history_earlier }),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    items(list) { e ->
                        Surface(onClick = { onOpen(e.url) }, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                            Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                SiteIcon(e.url, 22.dp)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(BrowserLogic.niceTitle(e.title, e.url), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    Text(BrowserLogic.display(e.url), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onRemove(e.url) }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun WebView.applyDesktop(on: Boolean) {
    settings.userAgentString = if (on) BrowserLogic.desktopUa(WebSettings.getDefaultUserAgent(context)) else ""
    settings.useWideViewPort = on
    settings.loadWithOverviewMode = on
    settings.setSupportZoom(true)
    settings.builtInZoomControls = on
    settings.displayZoomControls = false
}
