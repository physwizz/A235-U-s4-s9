package com.projectzest.player

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.core.animateFloatAsState
import kotlin.math.roundToInt
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    ui: PlayerUi, store: Store, lib: LibState, hasPermission: Boolean, onGrant: () -> Unit,
    act: LibActions, onOpenNow: () -> Unit, onToggle: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit, onRefresh: () -> Unit,
    settings: PlayerSettings, minDurSec: Int, onMinDur: (Int) -> Unit,
    excluded: Set<String>, onExclude: (String) -> Unit, onInclude: (String) -> Unit,
    onExport: (String, List<Track>) -> Unit, onImport: () -> Unit,
) {
    val d = lib.detail
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // الشريط السفلي ظاهر بس في الشاشة الرئيسية للمكتبة (مش جوه تفاصيل قايمة/فنان/ألبوم)
    val showNav = hasPermission && ui.library.isNotEmpty() && d == null
    fun openTab(t: LibTab) {
        lib.tab = t
        if (t in LIBRARY_TABS) lib.libraryTab = t
        settings.lastTab = t.name
    }
    val onNav: (LibNav) -> Unit = { n ->
        val tgt = navTarget(n, lib.libraryTab)
        // فلتر القوايم خاص بتاب Playlists، فمنسيبوش يتسرّب لبحث الأغاني
        if (tgt.clearQuery || lib.tab == LibTab.PLAYLISTS) lib.query = ""
        lib.searchOpen = tgt.searchOpen
        openTab(tgt.tab)
    }
    var newPlaylist by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var settingsDialog by remember { mutableStateOf(false) }
    var fadeSec by remember { mutableIntStateOf(settings.fadeSec) }
    var normalize by remember { mutableStateOf(settings.normalize) }
    var allAudio by remember { mutableStateOf(settings.allAudio) }
    var amoled by remember { mutableStateOf(settings.amoled) }
    var hideRec by remember { mutableStateOf(settings.hideRecordings) }
    var headsetPlay by remember { mutableStateOf(settings.startOnHeadset) }
    var historyTick by remember { mutableIntStateOf(0) }
    val libById = remember(ui.library) { ui.library.associateBy { it.id } }
    // المفضّلة كأغاني فعلية (بتتحدّث لما المفضّلة أو المكتبة يتغيّروا)
    val favTracks = remember(libById, store.favorites) { store.favorites.mapNotNull { libById[it] } }
    val shuffleFavorites: (() -> Unit)? = if (favTracks.isEmpty()) null else ({ act.playShuffled(favTracks) })
    val recentTracks = remember(ui.library) { ui.library.sortedByDescending { it.addedAt }.take(50) }
    val shuffleRecent: (() -> Unit)? = if (recentTracks.isEmpty()) null else ({ act.playShuffled(recentTracks) })
    val historyLabel = stringResource(R.string.recently_played)
    // السجل: بيتحدّث مع تغيّر الأغنية الحالية (الخدمة بتكتب فيه أول ما الأغنية تبدأ)
    val historyIds = remember(ui.current?.id, ui.playing, d?.kind, lib.tab, historyTick) {
        if (d?.kind == DetailKind.HISTORY || lib.tab == LibTab.PLAYLISTS || lib.tab == LibTab.HOME) store.history.ids() else emptyList()
    }
    val historyCount = remember(historyIds, libById) { historyIds.count { it in libById } }
    val favLabel = stringResource(R.string.favorites)
    val recentLabel = stringResource(R.string.recently_added)
    val topLabel = stringResource(R.string.most_played)
    // الأكثر تشغيلًا: بيتحدّث مع تغيّر الأغنية الحالية
    val topIdList = remember(ui.current?.id, d?.kind, lib.tab, historyTick) {
        if (d?.kind == DetailKind.TOP || lib.tab == LibTab.PLAYLISTS || lib.tab == LibTab.HOME) store.counts.top(50) else emptyList()
    }
    val historyTracks = remember(historyIds, libById) { historyIds.mapNotNull { libById[it] } }
    val shuffleHistory: (() -> Unit)? = if (historyTracks.isEmpty()) null else ({ act.playShuffled(historyTracks) })
    val topTracks = remember(topIdList, libById) { topIdList.mapNotNull { libById[it] } }
    val shuffleTop: (() -> Unit)? = if (topTracks.isEmpty()) null else ({ act.playShuffled(topTracks) })
    val duplicatesLabel = stringResource(R.string.duplicates)
    val dupTracks = remember(ui.library, d?.kind, settingsDialog) {
        if (d?.kind == DetailKind.DUPLICATES || settingsDialog) findDuplicateTracks(ui.library) else emptyList()
    }
    val removeFromPlaylistLabel = stringResource(R.string.remove_from_playlist)
    var songSort by remember { mutableStateOf(songSortOf(settings.songSort)) }
    var filterMenu by remember { mutableStateOf(false) }
    // البحث بيتطبّق بعد 180ms من آخر حرف (مش مع كل ضغطة): الفلترة والتجميع على المكتبة كلها تقيلة مع آلاف الأغاني.
    // مسح البحث بيتطبّق فورًا.
    var dq by remember { mutableStateOf(lib.query) }
    LaunchedEffect(lib.query) {
        if (lib.query.isEmpty()) dq = "" else { delay(180); dq = lib.query }
    }
    val songsSorted = remember(ui.library, dq, songSort) {
        sortTracks(ui.library.filter { matches(dq, it.title, it.artist, it.album, folderName(it.folder)) }, songSort)
    }
    val songsFiltered = remember(songsSorted, lib.durFilter, lib.fmtFilter, hideRec, dq) {
        songsSorted.filter { tr ->
            val mins = tr.durationMs / 60000f
            val durOk = when (lib.durFilter) {
                1 -> mins < 3f
                2 -> mins in 3f..6f
                3 -> mins > 6f
                4 -> mins > 1f
                else -> true
            }
            val ext = tr.path.substringAfterLast('.', "").lowercase()
            val fmtOk = when (lib.fmtFilter) {
                "loss" -> ext in setOf("flac", "wav", "alac", "aiff")
                "mp3" -> ext == "mp3"
                else -> true
            }
            // تسجيلات الصوت (Voice Recorder...) مخفية من تاب Songs إلا لو المستخدم بيدوّر بالاسم
            val recOk = !(hideRec && dq.isBlank() && isRecordingFolder(tr.folder))
            durOk && fmtOk && recOk
        }
    }
    val filtersActive = lib.durFilter != 0 || lib.fmtFilter != "all"
    // فلاتر الطول/الصيغة بتتحفظ بين مرات التشغيل
    LaunchedEffect(lib.durFilter, lib.fmtFilter) { settings.durFilter = lib.durFilter; settings.fmtFilter = lib.fmtFilter }
    var plSort by remember { mutableStateOf(settings.playlistSort) }
    var gsort by remember { mutableStateOf(groupSortOf(settings.groupSort)) }
    var gridView by remember { mutableStateOf(settings.albumGrid) }
    val q = dq.trim()
    // التجميع بيتحسب مرة واحدة لكل تحميل للمكتبة (مش مع كل حرف بحث)، وكل الأماكن بتفلتر عليه
    val artistGroups = remember(ui.library) { ui.library.groupBy { it.artist } }
    val albumGroups = remember(ui.library) { ui.library.groupBy { it.albumKey } }
    val artistMatches = remember(artistGroups, q) { if (q.isEmpty()) emptyList() else artistGroups.filter { matches(q, it.key) }.toList() }
    val albumMatches = remember(albumGroups, q) {
        if (q.isEmpty()) emptyList()
        else albumGroups.filter { e -> matches(q, e.value.first().album, e.value.first().artist, e.value.first().albumArtist) }.toList()
    }
    val artistHits = remember(artistMatches) { artistMatches.sortedWith(compareBy(nameComparator) { it.first }).take(6) }
    val albumHits = remember(albumMatches) { albumMatches.take(6) }
    val artistCount = artistMatches.size
    val albumCount = albumMatches.size
    val mainHeader: @Composable () -> Unit = {
                val sleepEnd by SleepTimer.endsAt.collectAsState()
                var tick by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
                LaunchedEffect(sleepEnd) {
                    while (sleepEnd != null) {
                        tick = android.os.SystemClock.elapsedRealtime()
                        delay(1000)
                    }
                }
                val sleepLeft = sleepEnd?.let { (it - tick).coerceAtLeast(0) }
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val titleRes = when (navOf(lib.tab, lib.searchOpen)) {
                            LibNav.HOME -> R.string.nav_home
                            LibNav.PLAYLISTS -> R.string.nav_playlists
                            LibNav.SEARCH -> R.string.nav_search
                            LibNav.LIBRARY -> R.string.nav_library
                        }
                        Text(stringResource(titleRes), color = Aurora.Text, fontSize = ZestSize.display, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (sleepLeft != null) {
                            Text(stringResource(R.string.sleep_left, formatTime(sleepLeft)), color = Aurora.Accent, fontSize = ZestSize.body, fontWeight = FontWeight.Medium)
                        }
                    }
                    val hasLib = hasPermission && ui.library.isNotEmpty()
                    // تصميم A: بحث + فلاتر في الهيدر، وأيقونة الإعدادات
                    if (!showNav && hasLib && lib.tab in LIBRARY_TABS) {
                        HeaderIcon(Icons.Rounded.Search, stringResource(R.string.nav_search), if (lib.searchOpen) Aurora.Accent else Aurora.Sub) {
                            if (lib.searchOpen) { lib.query = ""; lib.searchOpen = false } else lib.searchOpen = true
                        }
                    }
                    if (hasLib && lib.tab == LibTab.SONGS) {
                        HeaderIcon(Icons.Rounded.Tune, stringResource(R.string.filters), if (filtersActive) Aurora.Accent else Aurora.Sub) { filterMenu = true }
                    }
                    HeaderIcon(Icons.Rounded.Settings, stringResource(R.string.settings)) { settingsDialog = true }
                }
    }
    // شريط التنقل بيستخبى وانت نازل في القايمة ويرجع وانت طالع (المشغّل المصغّر ثابت)
    var navHidden by remember(lib.tab, lib.detail, lib.searchOpen) { mutableStateOf(false) }
    val navScroll = remember(lib.tab, lib.detail, lib.searchOpen) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y < -6f) navHidden = true else if (consumed.y > 6f || available.y > 6f) navHidden = false
                return Offset.Zero
            }
        }
    }
    // أكبر ارتفاع اتقاس للدوك (وهو مفتوح)، فالمسافة بتمشي مع حجم الخط
    var dockPx by remember(ui.current != null, showNav) { mutableIntStateOf(0) }
    val dockLive = remember { mutableIntStateOf(0) }
    val dockPad = if (dockPx > 0) with(LocalDensity.current) { dockPx.toDp() } + 8.dp
        else (if (ui.current != null) 96.dp else 12.dp) + (if (showNav) NavHeight else 0.dp)
    AuroraBackground {
        CompositionLocalProvider(LocalListBottomPad provides dockPad, LocalDockLive provides dockLive) {
        // تابلت / فولد: المحتوى يتوسّط بعرض أقصى ~880dp بدل ما القوايم تتمدّد على الشاشة كلها
        val sideGutter = ((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 880).coerceAtLeast(0) / 2).dp
        Column(Modifier.fillMaxSize().nestedScroll(navScroll).systemBarsPadding().padding(horizontal = 20.dp + sideGutter)) {
            if (d != null) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(Icons.Rounded.ArrowBack, stringResource(R.string.back), Aurora.Sub) { lib.detail = null }
                    Text(d.title, color = Aurora.Text, fontSize = ZestSize.display, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle, modifier = Modifier.padding(start = 4.dp))
                }
            } else if (!hasPermission || ui.library.isEmpty()) {
                mainHeader()
            }
            when {
                !hasPermission -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    WelcomeCard(needsPermission = true, onGrant = onGrant, onRefresh = onRefresh)
                }
                ui.library.isEmpty() -> {
                    // أول ثواني بعد منح الإذن: skeleton، بعدين رسالة فاضية
                    var showSkeleton by remember { mutableStateOf(true) }
                    LaunchedEffect(hasPermission) {
                        showSkeleton = true
                        delay(1600)
                        showSkeleton = false
                    }
                    if (showSkeleton) {
                        Column(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                            LibrarySkeleton()
                        }
                    } else {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            WelcomeCard(needsPermission = false, onGrant = onGrant, onRefresh = onRefresh)
                        }
                    }
                }
                d != null -> Column(Modifier.weight(1f)) {
                    val byId = ui.library.associateBy { it.id }
                    val tracks: List<Track> = when (d.kind) {
                        DetailKind.ARTIST -> ui.library.filter { it.artist == d.key }
                        DetailKind.ALBUM -> sortAlbumTracks(ui.library.filter { it.albumKey == d.key })   // بترتيب التراك مش أبجدي
                        DetailKind.FOLDER -> ui.library.filter { it.folder == d.key }
                        DetailKind.FAVORITES -> store.favorites.mapNotNull { byId[it] }
                        DetailKind.RECENT -> ui.library.sortedByDescending { it.addedAt }.take(50)
                        DetailKind.TOP -> topIdList.mapNotNull { byId[it] }
                        DetailKind.HISTORY -> historyIds.mapNotNull { byId[it] }
                        DetailKind.PLAYLIST -> (store.playlists[d.key] ?: emptyList()).mapNotNull { byId[it] }
                        DetailKind.DUPLICATES -> dupTracks
                    }
                    var hero by remember(d.key) { mutableStateOf(220f) }
                    val density = androidx.compose.ui.platform.LocalDensity.current.density
                    val collapse = remember(d.key, density) {
                        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                                if (available.y >= 0f) return androidx.compose.ui.geometry.Offset.Zero
                                val old = hero
                                hero = (old + available.y / density).coerceAtLeast(0f)
                                return androidx.compose.ui.geometry.Offset(0f, (hero - old) * density)
                            }
                            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                                if (available.y <= 0f) return androidx.compose.ui.geometry.Offset.Zero
                                val old = hero
                                hero = (old + available.y / density).coerceAtMost(220f)
                                return androidx.compose.ui.geometry.Offset(0f, (hero - old) * density)
                            }
                        }
                    }
                    val showHero = (d.kind == DetailKind.ALBUM || d.kind == DetailKind.ARTIST) && tracks.isNotEmpty()
                    val grow = remember(d.key) { androidx.compose.animation.core.Animatable(.55f) }
                    LaunchedEffect(d.key) { grow.animateTo(1f, androidx.compose.animation.core.tween(320)) }
                    if (showHero && hero > 1f) Box(Modifier.fillMaxWidth().height(hero.dp).graphicsLayer { scaleX = grow.value; scaleY = grow.value; alpha = grow.value }, contentAlignment = Alignment.Center) {
                        ArtBox(tracks.first(), 640, 72.dp, Modifier.size((hero - 12f).coerceAtLeast(0f).dp).clip(RoundedCornerShape(Aurora.rArt)))
                    }
                    if (tracks.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionChip(stringResource(R.string.play_all), Icons.Rounded.PlayArrow, Modifier.weight(1f), filled = true) { act.play(tracks, 0) }
                            ActionChip(stringResource(R.string.shuffle), Icons.Rounded.Shuffle, Modifier.weight(1f)) { act.playShuffled(tracks) }
                            if (d.kind == DetailKind.PLAYLIST || d.kind == DetailKind.FAVORITES) {
                                ActionChip(stringResource(R.string.export_m3u), Icons.Rounded.Share, Modifier.weight(1f)) { onExport(d.title, tracks) }
                            }
                            if (d.kind == DetailKind.HISTORY) {
                                ActionChip(stringResource(R.string.clear_history), Icons.Rounded.Delete, Modifier.weight(1f)) { store.history.clear(); historyTick++ }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionChip(stringResource(R.string.add_all_to_queue), Icons.Rounded.QueueMusic, Modifier.weight(1f)) { act.addAllToQueue(tracks) }
                            if (d.kind == DetailKind.PLAYLIST) {
                                ActionChip(stringResource(R.string.duplicate_playlist), Icons.Rounded.ContentCopy, Modifier.weight(1f)) {
                                    val copy = store.importPlaylist(d.key + " " + ctx.getString(R.string.copy_suffix), store.playlists[d.key] ?: emptyList())
                                    ZestMsg.show(ctx, ctx.getString(R.string.playlist_duplicated, copy))
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f).then(if (showHero) Modifier.nestedScroll(collapse) else Modifier)) {
                        TrackList(tracks, ui, store, act, onBrowse = { lib.detail = null; openTab(LibTab.SONGS) }, emptyText = when (d.kind) {
                            DetailKind.FAVORITES -> stringResource(R.string.no_favorites_yet)
                            DetailKind.PLAYLIST -> stringResource(R.string.empty_playlist)
                            DetailKind.HISTORY -> stringResource(R.string.empty_history)
                            else -> null
                        }, extra = { t ->
                            if (d.kind == DetailKind.PLAYLIST) listOf(removeFromPlaylistLabel to {
                                val at = store.playlists[d.key]?.indexOf(t.id) ?: -1
                                store.removeFromPlaylist(d.key, t.id)
                                ZestMsg.showWithUndo(ctx, ctx.getString(R.string.removed_from_playlist, t.title)) { store.insertIntoPlaylist(d.key, t.id, at) }
                            }) else emptyList()
                        })
                    }
                }
                else -> {
                    var topPx by remember { mutableIntStateOf(0) }
                    var titleHiddenPx by remember { mutableIntStateOf(0) }
                    val topDp = with(LocalDensity.current) { topPx.toDp() }
                    val scrim = when {
                        AuroraMode.light -> Aurora.LightBg
                        AuroraMode.amoled -> Color.Black
                        else -> Aurora.Bg
                    }
                    CompositionLocalProvider(LocalListTopPad provides (topDp - 10.dp).coerceAtLeast(0.dp)) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                            val swipePx = with(LocalDensity.current) { 90.dp.toPx() }
                            val tabHaptic = rememberHaptic()
                            Box(
                                Modifier.fillMaxSize().pointerInput(isRtl) {
                                    // سحب أفقي بين التابات (بيتعكس في RTL)
                                    var dx = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { dx = 0f },
                                        onDragCancel = { dx = 0f },
                                        onDragEnd = {
                                            if (kotlin.math.abs(dx) > swipePx) {
                                                val forward = (dx < 0f) != isRtl
                                                val n = swipeTarget(lib.tab, forward)
                                                if (n != null) { tabHaptic(); openTab(n) }
                                            }
                                        },
                                        onHorizontalDrag = { _, d -> dx += d },
                                    )
                                },
                            ) {
                        var refreshing by remember { mutableStateOf(false) }
                        val refreshScope = rememberCoroutineScope()
                        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                            isRefreshing = refreshing,
                            onRefresh = {
                                refreshScope.launch { refreshing = true; onRefresh(); delay(900); refreshing = false }
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                        Crossfade(targetState = lib.tab, animationSpec = tween(160), label = "libTab") { tabNow ->
                        when (tabNow) {
                            LibTab.HOME -> HomeTab(ui, libById, store, act, lib, historyIds, topIdList, onToggle)
                            LibTab.SONGS -> if (q.isNotEmpty() && songsFiltered.isEmpty()) NoResults(q) { lib.query = ""; lib.searchOpen = false } else TrackList(songsFiltered, ui, store, act, letterSections = songSort == SongSort.TITLE || songSort == SongSort.ARTIST, scrollLabel = { i, t ->
                                when (songSort) {
                                    SongSort.TITLE -> sectionLetter(t.title)
                                    SongSort.ARTIST -> sectionLetter(t.artist)
                                    else -> "${i + 1}"
                                }
                            })
                            LibTab.ARTISTS -> {
                                val groups = remember(artistGroups, dq, gsort) {
                                    sortGroups(artistGroups.filter { matches(dq, it.key) }.toList(), gsort) { it.first }
                                }
                                    if (q.isNotEmpty() && groups.isEmpty()) NoResults(q) { lib.query = ""; lib.searchOpen = false } else
Box(Modifier.fillMaxSize()) {
    val listSt = androidx.compose.foundation.lazy.rememberLazyListState()
                                        LazyColumn(Modifier.fillMaxSize(), state = listSt, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = LocalListTopPad.current, bottom = LocalListBottomPad.current)) {
                                            items(groups, key = { it.first }) { g ->
                                                GroupRow(g.first, stringResource(R.string.n_songs, g.second.size), g.second.first()) { lib.detail = Detail(DetailKind.ARTIST, g.first, g.first) }
                                            }
                                        }
    if (groups.size > 25) FastScrollBar(listSt, groups.size) { i -> sectionLetter(groups[i.coerceIn(0, groups.size - 1)].first) }
}
                            }
                            LibTab.ALBUMS -> {
                                // التجميع بـ albumKey: (اسم الألبوم + ALBUM_ARTIST) لو موجود، وإلا albumId. فألبوم Various Artists بيتجمّع
                                // وألبومين بنفس الاسم من فنانين مختلفين ميتدمجوش
                                val groups = remember(albumGroups, dq, gsort) {
                                    sortGroups(
                                        albumGroups.filter { e -> matches(dq, e.value.first().album, e.value.first().artist, e.value.first().albumArtist) }.toList(),
                                        gsort,
                                    ) { it.second.first().album }
                                }
                                    if (q.isNotEmpty() && groups.isEmpty()) NoResults(q) { lib.query = ""; lib.searchOpen = false }
                                    else if (gridView) {
                                        LazyVerticalGrid(
                                            columns = GridCells.Adaptive(148.dp),
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                            contentPadding = PaddingValues(top = LocalListTopPad.current, bottom = LocalListBottomPad.current),
                                        ) {
                                            items(groups, key = { it.first }) { g ->
                                                val first = g.second.first()
                                                Column(
                                                    Modifier.fillMaxWidth().clickable { lib.detail = Detail(DetailKind.ALBUM, g.first.toString(), first.album) },
                                                ) {
                                                    ArtBox(first, 256, 28.dp, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(Aurora.rMd)), fadeMs = 0)
                                                    Text(first.album, color = Aurora.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                                    Text(albumSubtitle(g.second), color = Aurora.Sub, fontSize = ZestSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    } else {
Box(Modifier.fillMaxSize()) {
    val listSt = androidx.compose.foundation.lazy.rememberLazyListState()
                                            LazyColumn(Modifier.fillMaxSize(), state = listSt, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = LocalListTopPad.current, bottom = LocalListBottomPad.current)) {
                                                items(groups, key = { it.first }) { g ->
                                                    val first = g.second.first()
                                                    GroupRow(first.album, albumSubtitle(g.second), first, large = true) { lib.detail = Detail(DetailKind.ALBUM, g.first.toString(), first.album) }
                                                }
                                            }
    if (groups.size > 25) FastScrollBar(listSt, groups.size) { i -> sectionLetter(groups[i.coerceIn(0, groups.size - 1)].second.first().album) }
}
                                    }
                            }
                            LibTab.FOLDERS -> {
                                val folderGroups = remember(ui.library) { ui.library.groupBy { it.folder } }
                                val groups = remember(folderGroups, dq) {
                                    folderGroups.filter { matches(dq, folderName(it.key), it.key) }
                                        .toList().sortedWith(compareBy(nameComparator) { folderName(it.first) })
                                }
                                if (q.isNotEmpty() && groups.isEmpty()) NoResults(q) { lib.query = ""; lib.searchOpen = false } else
                                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = LocalListTopPad.current, bottom = LocalListBottomPad.current)) {
                                    items(groups, key = { it.first }) { g ->
                                        val hiddenMsg = stringResource(R.string.folder_hidden, folderName(g.first))
                                        GroupRow(folderName(g.first), stringResource(R.string.n_songs, g.second.size), null, Icons.Rounded.Folder, onShuffle = { act.playShuffled(g.second) }, onHide = { onExclude(g.first); act.showUndo(hiddenMsg) { onInclude(g.first) } }) {
                                            lib.detail = Detail(DetailKind.FOLDER, g.first, folderName(g.first))
                                        }
                                    }
                                }
                            }
                            LibTab.PLAYLISTS -> {
                                val names = store.playlists.keys.filter { matches(lib.query, it) }.let { l ->
                                    when (plSort) {
                                        "NEWEST" -> l.reversed()
                                        "COUNT" -> l.sortedWith(compareByDescending<String> { store.playlists[it]?.size ?: 0 }.thenBy(nameComparator) { it })
                                        else -> l.sortedWith(nameComparator)
                                    }
                                }
                                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = LocalListTopPad.current, bottom = LocalListBottomPad.current)) {
                                    item { SectionLabel(stringResource(R.string.section_smart_lists)) }
                                    item {
                                        GroupRow(favLabel, stringResource(R.string.n_songs, store.favorites.size), null, Icons.Rounded.Favorite, onShuffle = shuffleFavorites, iconTint = Pink) {
                                            lib.detail = Detail(DetailKind.FAVORITES, "fav", favLabel)
                                        }
                                    }
                                    item {
                                        GroupRow(recentLabel, stringResource(R.string.n_songs, minOf(50, ui.library.size)), null, Icons.Rounded.FiberNew, onShuffle = shuffleRecent, iconTint = ShortcutOrange) {
                                            lib.detail = Detail(DetailKind.RECENT, "recent", recentLabel)
                                        }
                                    }
                                    item {
                                        GroupRow(historyLabel, stringResource(R.string.n_songs, historyCount), null, Icons.Rounded.History, onShuffle = shuffleHistory, iconTint = ShortcutTeal) {
                                            lib.detail = Detail(DetailKind.HISTORY, "history", historyLabel)
                                        }
                                    }
                                    item {
                                        GroupRow(topLabel, stringResource(R.string.n_songs, topIdList.size), null, Icons.Rounded.TrendingUp, onShuffle = shuffleTop, iconTint = ShortcutPurple) {
                                            lib.detail = Detail(DetailKind.TOP, "top", topLabel)
                                        }
                                    }
                                    item { SectionLabel(stringResource(R.string.section_my_playlists)) }
                                    item {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ActionChip(stringResource(R.string.new_playlist), Icons.Rounded.Add, Modifier.weight(1f), filled = true) { newPlaylist = true }
                                            ActionChip(stringResource(R.string.import_m3u), Icons.Rounded.FileDownload, Modifier.weight(1f)) { onImport() }
                                        }
                                    }
                                    // فلترة أسماء القوايم (كانت بتتعمل من أيقونة البحث في الهيدر وراحت لما شلناها)
                                    if (store.playlists.size >= 4 || lib.query.isNotEmpty()) item {
                                        androidx.compose.material3.OutlinedTextField(
                                            value = lib.query, onValueChange = { lib.query = it }, singleLine = true,
                                            placeholder = { Text(stringResource(R.string.playlists_filter_hint)) },
                                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Aurora.Sub) },
                                            trailingIcon = if (lib.query.isNotEmpty()) ({ IconBtn(Icons.Rounded.Close, stringResource(R.string.clear), Aurora.Sub) { lib.query = "" } }) else null,
                                            shape = RoundedCornerShape(Aurora.rMd),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = Aurora.Text, unfocusedTextColor = Aurora.Text,
                                                focusedBorderColor = Aurora.Accent, unfocusedBorderColor = Color.White.copy(alpha = .18f),
                                                cursorColor = Aurora.Accent, focusedPlaceholderColor = Aurora.Sub, unfocusedPlaceholderColor = Aurora.Sub,
                                                focusedContainerColor = Color.White.copy(alpha = .06f),
                                                unfocusedContainerColor = Color.White.copy(alpha = .04f),
                                            ),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (store.playlists.size >= 2) item {
                                        val sortLabel = stringResource(when (plSort) { "NEWEST" -> R.string.sort_newest; "COUNT" -> R.string.sort_count; else -> R.string.sort_name })
                                        Text(
                                            stringResource(R.string.sort_by) + ": " + sortLabel, color = Aurora.Text, fontSize = ZestSize.body,
                                            modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(AuroraTone.fill)
                                                .clickable {
                                                    plSort = when (plSort) { "NAME" -> "NEWEST"; "NEWEST" -> "COUNT"; else -> "NAME" }
                                                    settings.playlistSort = plSort
                                                }.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                    if (names.isEmpty() && lib.query.isEmpty()) item {
                                        Text(stringResource(R.string.no_playlists_yet), color = Aurora.Sub, fontSize = ZestSize.body, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
                                    }
                                    items(names, key = { it }) { n ->
                                        Box(Modifier.animateItem()) {
                                        val plTracks = (store.playlists[n] ?: emptyList()).mapNotNull { libById[it] }
                                        val deletedMsg = stringResource(R.string.playlist_deleted, n)
                                        val doDelete = {
                                            val ids = store.playlists[n].orEmpty()
                                            store.deletePlaylist(n)
                                            act.showUndo(deletedMsg) { store.importPlaylist(n, ids) }
                                        }
                                        SwipeActionRow(
                                            onStart = { if (plTracks.isNotEmpty()) act.playShuffled(plTracks) },
                                            onEnd = doDelete,
                                            startIcon = Icons.Rounded.Shuffle, endIcon = Icons.Rounded.Delete,
                                            startDesc = stringResource(R.string.shuffle), endDesc = stringResource(R.string.delete_playlist),
                                            startColor = Color(0xFF2E7D5B).copy(alpha = .72f), endColor = Color(0xFFE5484D).copy(alpha = .72f),
                                        ) {
                                            GroupRow(n, stringResource(R.string.n_songs, store.playlists[n]?.size ?: 0), null, Icons.Rounded.QueueMusic, onDelete = doDelete, onRename = { renaming = n }, onShuffle = if (plTracks.isEmpty()) null else ({ act.playShuffled(plTracks) })) {
                                                lib.detail = Detail(DetailKind.PLAYLIST, n, n)
                                            }
                                        }
                                        }
                                    }
                                }
                            }
                        }
                        }
                        }
                    }
                            val statusTopPx = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toFloat() }
                            Column(
                                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                                    .onSizeChanged { topPx = it.height + titleHiddenPx }
                                    .drawBehind {
                                        // scrim بعرض الشاشة كلها وبيمتد ورا الـ status bar، وبيتلاشى تدريجي بدل المربع الصلب
                                        val e = 20.dp.toPx()
                                        val top = -statusTopPx
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                0f to scrim.copy(alpha = .88f),
                                                .6f to scrim.copy(alpha = .62f),
                                                1f to Color.Transparent,
                                                startY = top, endY = size.height,
                                            ),
                                            topLeft = Offset(-e, top),
                                            size = Size(size.width + 2 * e, size.height - top),
                                        )
                                    }
                                    .padding(horizontal = 4.dp),
                            ) {
                                // العنوان بينطوي وانت نازل، والتابات بتفضل
                                val titleFrac by animateFloatAsState(if (navHidden) 0f else 1f, tween(180), label = "libTitle")
                                Box(
                                    Modifier.clipToBounds().layout { measurable, constraints ->
                                        val p = measurable.measure(constraints)
                                        val h = (p.height * titleFrac).roundToInt()
                                        titleHiddenPx = p.height - h
                                        layout(p.width, h) { if (h > 0) p.place(0, h - p.height) }
                                    },
                                ) { mainHeader() }
                    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    // بعد ما تقفل الكيبورد والنص فاضي، الحقل بيتطوي لشريط صغير ويتفتح بالضغط
                    var searchCollapsed by remember(lib.searchOpen) { mutableStateOf(false) }
                    var hadFocus by remember(lib.searchOpen, searchCollapsed) { mutableStateOf(false) }
                    if (lib.searchOpen && searchCollapsed && lib.query.isEmpty()) {
                        val pill = RoundedCornerShape(Aurora.rPill)
                        Row(
                            Modifier.fillMaxWidth().height(40.dp).clip(pill).background(AuroraTone.fill).border(1.dp, AuroraTone.edge, pill)
                                .clickable { searchCollapsed = false }.padding(start = 14.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = Aurora.Sub, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.search_hint), color = Aurora.Sub, fontSize = ZestSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp))
                            IconBtn(Icons.Rounded.Close, stringResource(R.string.clear), Aurora.Sub, 40.dp, 18.dp) { lib.query = ""; lib.searchOpen = false }
                        }
                    } else if (lib.searchOpen) {
                        OutlinedTextField(
                            value = lib.query, onValueChange = { lib.query = it }, singleLine = true,
                            placeholder = { Text(stringResource(R.string.search_hint)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Aurora.Sub) },
                            trailingIcon = { IconBtn(Icons.Rounded.Close, stringResource(R.string.clear), Aurora.Sub) { lib.query = ""; lib.searchOpen = false } },
                            shape = RoundedCornerShape(Aurora.rMd),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Aurora.Text, unfocusedTextColor = Aurora.Text,
                                focusedBorderColor = Aurora.Accent, unfocusedBorderColor = Color.White.copy(alpha = .18f),
                                cursorColor = Aurora.Accent, focusedPlaceholderColor = Aurora.Sub, unfocusedPlaceholderColor = Aurora.Sub,
                                focusedContainerColor = Color.White.copy(alpha = .06f),
                                unfocusedContainerColor = Color.White.copy(alpha = .04f),
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(searchFocus).onFocusChanged {
                                if (it.isFocused) hadFocus = true
                                else if (hadFocus && lib.query.isEmpty()) searchCollapsed = true
                            },
                        )
                        LaunchedEffect(Unit) { searchFocus.requestFocus() }
                    }
                    if (lib.tab in LIBRARY_TABS) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LIBRARY_TABS.forEach { t -> LibPill(stringResource(t.labelRes), lib.tab == t, Modifier.weight(1f)) { openTab(t) } }
                    }
                        if (lib.tab == LibTab.SONGS) {
                            if (q.isNotEmpty() && (artistHits.isNotEmpty() || albumHits.isNotEmpty())) {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    artistHits.forEach { g ->
                                        Text(
                                            g.first, color = Aurora.Text, fontSize = ZestSize.body, maxLines = 1,
                                            modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Aurora.Accent.copy(alpha = .22f))
                                                .clickable { lib.detail = Detail(DetailKind.ARTIST, g.first, g.first) }.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                    albumHits.forEach { g ->
                                        val first = g.second.first()
                                        Text(
                                            first.album, color = Aurora.Text, fontSize = ZestSize.body, maxLines = 1,
                                            modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .12f))
                                                .clickable { lib.detail = Detail(DetailKind.ALBUM, g.first.toString(), first.album) }.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }
                            if (songsFiltered.isNotEmpty()) {
                              Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (q.isNotEmpty()) stringResource(R.string.n_songs, songsFiltered.size) +
                                        (if (artistCount > 0) " · " + stringResource(R.string.n_artists, artistCount) else "") +
                                        (if (albumCount > 0) " · " + stringResource(R.string.n_albums, albumCount) else "")
                                    else stringResource(R.string.n_songs, songsFiltered.size) + " · " + formatTotal(songsFiltered.sumOf { it.durationMs }),
                                    color = Aurora.Sub, fontSize = ZestSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
                                    MiniChip(Icons.Rounded.Shuffle, stringResource(R.string.shuffle), Aurora.Accent) { act.playShuffled(songsFiltered) }
                                    MiniChip(Icons.Rounded.SwapVert, stringResource(songSortLabelRes(songSort)), Aurora.Sub) { filterMenu = true }
                                }
                              }
                            }
                        }
                        if (lib.tab == LibTab.ARTISTS || lib.tab == LibTab.ALBUMS) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GroupSortChip(gsort) { gsort = it; settings.groupSort = it.name }
                                if (lib.tab == LibTab.ALBUMS) {
                                    Spacer(Modifier.weight(1f))
                                    IconBtn(if (gridView) Icons.Rounded.ViewList else Icons.Rounded.GridView, stringResource(R.string.album_grid_title), Aurora.Sub) {
                                        gridView = !gridView; settings.albumGrid = gridView
                                    }
                                }
                            }
                        }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }
        }
        }
        val miniPlayer: @Composable (Modifier, Boolean) -> Unit = { mod, docked ->
            ui.current?.let { t ->
                MiniPlayer(
                    ui, t, onOpenNow, onToggle, onPrev, onNext,
                    onPlayNext = { act.playNext(it) },
                    onAddToQueue = { act.addToQueue(it) },
                    onToggleFavorite = { toggleFavWithUndo(ctx, store, it.id) },
                    isFavorite = t.id in store.favorites,
                    modifier = mod,
                    docked = docked,
                )
            }
        }
        if (showNav) {
            // دوك واحد عايم: المشغّل المصغّر فوق وشريط التنقل تحته
            val dockShape = RoundedCornerShape(30.dp)
            val dockTint = ui.current?.let { rememberArtTint(it) }
            val dockColor = lerp(DockSurface, dockTint ?: Aurora.Accent, .12f)
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .onSizeChanged { dockPx = maxOf(dockPx, it.height); dockLive.intValue = it.height }
                    .padding(start = 12.dp, end = 12.dp, bottom = DockGap).fillMaxWidth()
                    .shadow(14.dp, dockShape, clip = false)
                    .background(dockColor, dockShape)
                    .border(1.dp, AuroraTone.edge, dockShape)
                    .clip(dockShape)
                    .pointerInput(Unit) { detectTapGestures { } },   // الضغط على الفراغ ما يعديش للقايمة اللي تحت
            ) {
                miniPlayer(Modifier, true)
                AnimatedVisibility(visible = !navHidden || ui.current == null) {
                    LibraryBottomNav(navOf(lib.tab, lib.searchOpen), onNav)
                }
            }
        } else {
            miniPlayer(Modifier.align(Alignment.BottomCenter).systemBarsPadding().onSizeChanged { dockPx = maxOf(dockPx, it.height); dockLive.intValue = it.height }.padding(start = 20.dp, end = 20.dp), false)
        }
    }
    if (filterMenu) {
        val sortOpts = listOf(
            SongSort.TITLE to R.string.sort_title, SongSort.ARTIST to R.string.sort_artist,
            SongSort.NEWEST to R.string.sort_newest, SongSort.LONGEST to R.string.sort_longest,
        )
        val durOpts = listOf(0 to stringResource(R.string.filter_all), 4 to ">1m", 1 to "<3m", 2 to "3–6m", 3 to ">6m")
        val fmtOpts = listOf("all" to stringResource(R.string.filter_any), "mp3" to "MP3", "loss" to stringResource(R.string.filter_lossless))
        OptionsSheet(onDismiss = { filterMenu = false }) {
            SheetSectionTitle(stringResource(R.string.sort_by))
            PillRow(sortOpts.map { (sv, label) -> stringResource(label) to (sv == songSort) }) { i ->
                val sv = sortOpts[i].first
                songSort = sv; settings.songSort = sv.name
            }
            SheetSectionTitle(stringResource(R.string.filter_duration))
            PillRow(durOpts.map { (id, label) -> label to (lib.durFilter == id) }) { i -> lib.durFilter = durOpts[i].first }
            SheetSectionTitle(stringResource(R.string.filter_format))
            PillRow(fmtOpts.map { (id, label) -> label to (lib.fmtFilter == id) }) { i -> lib.fmtFilter = fmtOpts[i].first }
            if (filtersActive) TextButton(onClick = { lib.durFilter = 0; lib.fmtFilter = "all" }, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.filters_reset), color = Aurora.Accent)
            }
        }
    }
    renaming?.let { old ->
        NameDialog(stringResource(R.string.rename_playlist), stringResource(R.string.save), onConfirm = { n -> store.renamePlaylist(old, n); renaming = null }, onDismiss = { renaming = null }, initial = old)
    }
    if (settingsDialog) {
        var confirmRestore by remember { mutableStateOf(false) }
        var confirmClearHistory by remember { mutableStateOf(false) }
        var lightOn by remember { mutableStateOf(settings.lightTheme) }
        var followSys by remember { mutableStateOf(settings.followSystem) }
        var sq by remember { mutableStateOf("") }
        var page by remember { mutableStateOf(SettingsPage.HUB) }
        val pageTitle = stringResource(page.title)
        // الرجوع من صفحة قسم بيرجّع للرئيسية الأول، ومن الرئيسية بيقفل الإعدادات
        val settingsBack: () -> Unit = {
            if (page != SettingsPage.HUB) { page = SettingsPage.HUB } else { settingsDialog = false }
        }
        Dialog(onDismissRequest = settingsBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            EdgeToEdgeDialogWindow(lightBars = lightOn)
            AuroraBackground {
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp)) {
                    Row(Modifier.fillMaxWidth().offset(x = (-12).dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(Icons.Rounded.ArrowBack, stringResource(R.string.back), Aurora.Sub) { settingsBack() }
                        Text(pageTitle, color = Aurora.Text, fontSize = ZestSize.display, fontWeight = FontWeight.Bold)
                    }
                    if (page == SettingsPage.HUB) OutlinedTextField(
                        value = sq, onValueChange = { sq = it }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Aurora.Sub) },
                        trailingIcon = { if (sq.isNotEmpty()) IconBtn(Icons.Rounded.Close, stringResource(R.string.clear), Aurora.Sub) { sq = "" } },
                        shape = RoundedCornerShape(Aurora.rMd),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Aurora.Text, unfocusedTextColor = Aurora.Text,
                            focusedBorderColor = Aurora.Accent, unfocusedBorderColor = AuroraTone.edge,
                            cursorColor = Aurora.Accent, focusedPlaceholderColor = Aurora.Sub, unfocusedPlaceholderColor = Aurora.Sub,
                            focusedContainerColor = AuroraTone.fillSoft, unfocusedContainerColor = AuroraTone.fillSoft,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    )
                    val pageScroll = remember(page) { androidx.compose.foundation.ScrollState(0) }   // كل صفحة بتبدأ من فوق
                    Column(Modifier.weight(1f).verticalScroll(pageScroll).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        var dynOn by remember { mutableStateOf(settings.dynamicColor) }
                        var coverOn by remember { mutableStateOf(settings.coverTheme) }
                        var animOn by remember { mutableStateOf(settings.animatedTheme) }
                        var locateOn by remember { mutableStateOf(settings.locatePill) }
                        var delOn by remember { mutableStateOf(settings.deleteAction) }
                        var waveOn by remember { mutableStateOf(settings.waveform) }
                        var vizOn by remember { mutableStateOf(settings.visualizer) }
                        var carOn by remember { mutableStateOf(settings.carMode) }
                        var gridOn by remember { mutableStateOf(settings.albumGrid) }
                        var monoOn by remember { mutableStateOf(settings.mono) }
                        var balanceV by remember { mutableFloatStateOf(settings.balance) }
                        val themeMode = if (followSys) 3 else if (lightOn) 2 else if (amoled) 1 else 0
                        val hitLook = settingHit(sq, *LOOK_IDS)
                        val hitPlayback = settingHit(sq, *PLAYBACK_IDS)
                        val hitLibrary = settingHit(sq, *LIBRARY_IDS)
                        val hitAdvanced = settingHit(sq, *ADVANCED_IDS)
                        // أثناء البحث بتظهر كل الأقسام المطابقة، ومن غيره قسم الصفحة المفتوحة بس
                        val searching = sq.isNotBlank()
                        fun shows(p: SettingsPage, hit: Boolean) = if (searching) hit else page == p

                        if (!searching && page == SettingsPage.HUB) {
                            val dot = " · "
                            val themeName = stringResource(listOf(R.string.theme_dark, R.string.theme_amoled, R.string.theme_light, R.string.theme_system)[themeMode])
                            val npName = stringResource(listOf(R.string.np_square, R.string.np_vinyl, R.string.np_full).let { it[settings.npStyle.coerceIn(it.indices)] })
                            val waveName = stringResource(R.string.waveform_title)
                            val fadeText = stringResource(R.string.hub_fade) + ": " +
                                if (fadeSec == 0) stringResource(R.string.crossfade_off) else stringResource(R.string.seconds_n, fadeSec)
                            val normText = stringResource(R.string.hub_normalize) + ": " +
                                stringResource(if (normalize) R.string.state_on else R.string.state_off)
                            val lengthText = stringResource(R.string.hub_min_length) + ": " +
                                if (minDurSec == 0) stringResource(R.string.any_length) else stringResource(R.string.seconds_n, minDurSec)
                            val lyricsText = stringResource(R.string.hub_lyrics) + ": " +
                                stringResource(if (settings.lyricsTree != null) R.string.hub_set else R.string.lyrics_folder_none)
                            Column(Modifier.fillMaxWidth().settingsSurface()) {
                                HubRow(stringResource(R.string.section_look), listOfNotNull(themeName, npName, waveName.takeIf { waveOn }).joinToString(dot), Icons.Rounded.Palette) { page = SettingsPage.LOOK }
                                HubDivider()
                                HubRow(stringResource(R.string.section_playback), fadeText + dot + normText, Icons.Rounded.GraphicEq) { page = SettingsPage.PLAYBACK }
                                HubDivider()
                                HubRow(stringResource(R.string.section_library), lengthText + dot + lyricsText, Icons.Rounded.LibraryMusic) { page = SettingsPage.LIBRARY }
                                HubDivider()
                                HubRow(stringResource(R.string.section_advanced), stringResource(R.string.duplicates) + dot + stringResource(R.string.section_gestures), Icons.Rounded.Tune) { page = SettingsPage.ADVANCED }
                            }

                            Text(stringResource(R.string.settings_quick), color = Aurora.Sub, fontWeight = FontWeight.Bold, fontSize = ZestSize.body)
                            Column(Modifier.fillMaxWidth().settingsSurface().padding(horizontal = 16.dp, vertical = 6.dp)) {
                                QuickRow(stringResource(R.string.car_mode_title), Icons.Rounded.DirectionsCar, carOn) { carOn = it; settings.carMode = it }
                                QuickRow(stringResource(R.string.headset_autoplay), Icons.Rounded.Headphones, headsetPlay) { headsetPlay = it; settings.startOnHeadset = it }
                                QuickRow(stringResource(R.string.mono_title), Icons.Rounded.Hearing, monoOn) { monoOn = it; settings.mono = it; StereoState.mono = it }
                            }

                            // خانة المطوّر: بتفتح تليجرام على حساب المطوّر (ولو تليجرام مش متسطّب بتفتح الرابط في المتصفح)
                            val devCtx = androidx.compose.ui.platform.LocalContext.current
                            Column(Modifier.fillMaxWidth().settingsSurface()) {
                                HubRow(stringResource(R.string.developer_title), DEVELOPER_TELEGRAM, Icons.Rounded.Send) { openDeveloperTelegram(devCtx) }
                            }
                        }

                        if (shows(SettingsPage.LOOK, hitLook)) SettingsCard(stringResource(R.string.section_look), Icons.Rounded.Palette, header = searching) {
                            if (rowHit(sq, R.string.section_look, R.string.theme_dark, R.string.theme_amoled, R.string.theme_light, R.string.theme_system)) ThemePicker(themeMode) { m ->
                                followSys = m == 3; settings.followSystem = followSys; AuroraMode.followSystem = followSys
                                if (m != 3) {
                                    lightOn = m == 2; settings.lightTheme = lightOn; AuroraMode.light = lightOn
                                    amoled = m == 1; settings.amoled = amoled; AuroraMode.amoled = amoled
                                }
                            }
                            if (rowHit(sq, R.string.section_look, R.string.color_theme, R.string.np_style, R.string.wave_style)) StylePickers(settings)
                            if (rowHit(sq, R.string.section_look, R.string.cover_theme_title, R.string.cover_theme_sub)) SwitchRow(stringResource(R.string.cover_theme_title), stringResource(R.string.cover_theme_sub), coverOn) { coverOn = it; settings.coverTheme = it; AuroraMode.coverTheme = it }
                            if (rowHit(sq, R.string.section_look, R.string.animated_theme_title, R.string.animated_theme_sub)) SwitchRow(stringResource(R.string.animated_theme_title), stringResource(R.string.animated_theme_sub), animOn) { animOn = it; settings.animatedTheme = it; AuroraMode.animatedTheme = it }
                            if (rowHit(sq, R.string.section_look, R.string.dynamic_color_title, R.string.dynamic_color_sub)) SwitchRow(stringResource(R.string.dynamic_color_title), stringResource(R.string.dynamic_color_sub), dynOn) { dynOn = it; settings.dynamicColor = it; AuroraMode.dynamicColor = it }
                            if (rowHit(sq, R.string.section_look, R.string.locate_pill_title, R.string.locate_pill_sub)) SwitchRow(stringResource(R.string.locate_pill_title), stringResource(R.string.locate_pill_sub), locateOn) { locateOn = it; settings.locatePill = it; UiPrefs.locatePill = it }
                            if (rowHit(sq, R.string.section_look, R.string.waveform_title, R.string.waveform_sub)) SwitchRow(stringResource(R.string.waveform_title), stringResource(R.string.waveform_sub), waveOn) { waveOn = it; settings.waveform = it }
                            if (rowHit(sq, R.string.section_look, R.string.visualizer_title, R.string.visualizer_sub)) SwitchRow(stringResource(R.string.visualizer_title), stringResource(R.string.visualizer_sub), vizOn) { vizOn = it; settings.visualizer = it }
                            if (rowHit(sq, R.string.section_look, R.string.car_mode_title, R.string.car_mode_sub)) SwitchRow(stringResource(R.string.car_mode_title), stringResource(R.string.car_mode_sub), carOn) { carOn = it; settings.carMode = it }
                            if (rowHit(sq, R.string.section_look, R.string.album_grid_title, R.string.album_grid_sub)) SwitchRow(stringResource(R.string.album_grid_title), stringResource(R.string.album_grid_sub), gridOn) { gridOn = it; settings.albumGrid = it; gridView = it }
                        }

                        if (shows(SettingsPage.PLAYBACK, hitPlayback)) SettingsCard(stringResource(R.string.section_playback), Icons.Rounded.GraphicEq, header = searching) {
                            if (rowHit(sq, R.string.section_playback, R.string.crossfade_title, R.string.crossfade_sub)) SliderBlock(
                                stringResource(R.string.crossfade_title), stringResource(R.string.crossfade_sub),
                                if (fadeSec == 0) stringResource(R.string.crossfade_off) else stringResource(R.string.seconds_n, fadeSec),
                            ) {
                                Slider(
                                    value = fadeSec.toFloat(),
                                    onValueChange = { fadeSec = it.toInt() },
                                    onValueChangeFinished = { settings.fadeSec = fadeSec },
                                    valueRange = 0f..12f,
                                    steps = 11,
                                    colors = auroraSliderColors(),
                                )
                            }
                            // مفيش crossfade متراكب (اتشال: ExoPlayer بيشغّل أغنية واحدة في المرة)، و"Gapless" ExoPlayer بيعمله دايمًا.
                            if (rowHit(sq, R.string.section_playback, R.string.normalize_title, R.string.normalize_sub)) SwitchRow(stringResource(R.string.normalize_title), stringResource(R.string.normalize_sub), normalize) { normalize = it; settings.normalize = it }
                            if (rowHit(sq, R.string.section_playback, R.string.headset_autoplay, R.string.headset_autoplay_sub)) SwitchRow(stringResource(R.string.headset_autoplay), stringResource(R.string.headset_autoplay_sub), headsetPlay) { headsetPlay = it; settings.startOnHeadset = it }
                            if (rowHit(sq, R.string.section_playback, R.string.mono_title, R.string.mono_sub)) SwitchRow(stringResource(R.string.mono_title), stringResource(R.string.mono_sub), monoOn) { monoOn = it; settings.mono = it; StereoState.mono = it }
                            if (rowHit(sq, R.string.section_playback, R.string.balance_title)) SliderBlock(stringResource(R.string.balance_title), null, balanceLabel(balanceV)) {
                                // اتجاه ثابت (LTR) حتى في العربي: الشمال شمال فعلًا، مش بيتعكس مع الـ RTL
                                CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                                    Slider(
                                        value = balanceV,
                                        onValueChange = { balanceV = snapBalance(it); StereoState.balance = balanceV },
                                        onValueChangeFinished = { settings.balance = balanceV },
                                        valueRange = -1f..1f,
                                        colors = auroraSliderColors(),
                                    )
                                }
                            }
                        }

                        if (shows(SettingsPage.LIBRARY, hitLibrary)) SettingsCard(stringResource(R.string.section_library), Icons.Rounded.LibraryMusic, header = searching) {
                            if (rowHit(sq, R.string.section_library, R.string.delete_action_title, R.string.delete_action_sub)) SwitchRow(stringResource(R.string.delete_action_title), stringResource(R.string.delete_action_sub), delOn) { delOn = it; settings.deleteAction = it; UiPrefs.deleteAction = it }
                            if (rowHit(sq, R.string.section_library, R.string.min_length_title)) SliderBlock(
                                stringResource(R.string.min_length_title), null,
                                if (minDurSec == 0) stringResource(R.string.any_length) else stringResource(R.string.seconds_n, minDurSec),
                            ) {
                                Slider(
                                    value = minDurSec.toFloat(),
                                    onValueChange = { onMinDur(it.toInt()) },
                                    valueRange = 0f..60f,
                                    steps = 11,
                                    colors = auroraSliderColors(),
                                )
                            }
                            if (rowHit(sq, R.string.section_library, R.string.all_audio_title, R.string.all_audio_sub)) SwitchRow(stringResource(R.string.all_audio_title), stringResource(R.string.all_audio_sub), allAudio) {
                                allAudio = it; settings.allAudio = it; onRefresh()   // بنعيد تحميل المكتبة بالفلتر الجديد
                            }
                            if (rowHit(sq, R.string.section_library, R.string.hide_recordings_title, R.string.hide_recordings_sub)) SwitchRow(stringResource(R.string.hide_recordings_title), stringResource(R.string.hide_recordings_sub), hideRec) {
                                hideRec = it; settings.hideRecordings = it
                            }
                            if (rowHit(sq, R.string.section_library, R.string.lyrics_folder_title, R.string.lyrics_folder_sub)) run {
                                val lyricsCtx = androidx.compose.ui.platform.LocalContext.current
                                var tree by remember { mutableStateOf(settings.lyricsTree) }
                                val pickTree = androidx.activity.compose.rememberLauncherForActivityResult(
                                    androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
                                ) { uri ->
                                    if (uri != null) {
                                        try {
                                            lyricsCtx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        } catch (_: Exception) { }
                                        settings.lyricsTree = uri.toString()
                                        tree = uri.toString()
                                    }
                                }
                                Text(stringResource(R.string.lyrics_folder_title), color = Aurora.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                                Text(stringResource(R.string.lyrics_folder_sub), color = Aurora.Sub, fontSize = ZestSize.caption)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        tree?.let { lyricsTreeLabel(it) } ?: stringResource(R.string.lyrics_folder_none),
                                        color = Aurora.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { pickTree.launch(null) }) { Text(stringResource(R.string.lyrics_folder_choose)) }
                                    if (tree != null) TextButton(onClick = { settings.lyricsTree = null; tree = null }) { Text(stringResource(R.string.clear)) }
                                }
                            }
                            if (rowHit(sq, R.string.section_library, R.string.hidden_folders)) {
                                Text(stringResource(R.string.hidden_folders), color = Aurora.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                                if (excluded.isEmpty()) Text(stringResource(R.string.no_hidden_folders), color = Aurora.Sub, fontSize = ZestSize.body, modifier = Modifier.padding(top = 4.dp))
                                excluded.sorted().forEach { f ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(folderName(f), color = Aurora.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(f, color = Aurora.Sub, fontSize = ZestSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        TextButton(onClick = { onInclude(f) }) { Text(stringResource(R.string.show_folder)) }
                                    }
                                }
                            }
                        }

                        if (shows(SettingsPage.ADVANCED, hitAdvanced)) SettingsCard(stringResource(R.string.section_advanced), Icons.Rounded.Tune, header = searching) {
                            if (rowHit(sq, R.string.section_advanced, R.string.duplicates, R.string.duplicates_sub)) ToolRow(
                                stringResource(R.string.duplicates),
                                stringResource(R.string.duplicates_sub) + (if (dupTracks.isNotEmpty()) " · " + stringResource(R.string.n_songs, dupTracks.size) else ""),
                            ) {
                                lib.detail = Detail(DetailKind.DUPLICATES, "duplicates", duplicatesLabel)
                                settingsDialog = false
                            }
                            if (rowHit(sq, R.string.section_advanced, R.string.clear_play_data_title, R.string.clear_play_data_sub)) ToolRow(
                                stringResource(R.string.clear_play_data_title),
                                stringResource(R.string.clear_play_data_sub),
                            ) { confirmClearHistory = true }
                            if (rowHit(sq, R.string.section_advanced, R.string.gesture_hint_reset_title, R.string.gesture_hint_reset_sub)) ToolRow(
                                stringResource(R.string.gesture_hint_reset_title),
                                stringResource(R.string.gesture_hint_reset_sub),
                            ) {
                                settings.gestureHintSeen = false
                                ZestMsg.show(ctx, ctx.getString(R.string.gesture_hint_reset_done))
                            }
                            if (rowHit(sq, R.string.section_advanced, R.string.section_sleep, R.string.sleep_hint)) TipRow(Icons.Rounded.Bedtime, stringResource(R.string.section_sleep), stringResource(R.string.sleep_hint))
                            if (rowHit(sq, R.string.section_advanced, R.string.section_gestures, R.string.gestures_hint)) TipRow(Icons.Rounded.TouchApp, stringResource(R.string.section_gestures), stringResource(R.string.gestures_hint))
                        }

                        if (sq.isNotBlank() && !(hitLook || hitPlayback || hitLibrary || hitAdvanced)) {
                            Text(stringResource(R.string.settings_no_results), color = Aurora.Sub, modifier = Modifier.padding(top = 8.dp))
                        }

                        if (!searching && page == SettingsPage.HUB) OutlinedButton(onClick = { confirmRestore = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.restore_defaults), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
        if (confirmClearHistory) {
            AlertDialog(
                onDismissRequest = { confirmClearHistory = false },
                title = { Text(stringResource(R.string.clear_play_data_title)) },
                text = { Text(stringResource(R.string.clear_play_data_msg)) },
                confirmButton = {
                    TextButton(onClick = {
                        store.history.clear(); store.counts.clear(); historyTick++
                        confirmClearHistory = false
                        ZestMsg.show(ctx, ctx.getString(R.string.clear_play_data_done))
                    }) { Text(stringResource(R.string.clear)) }
                },
                dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        if (confirmRestore) {
            AlertDialog(
                onDismissRequest = { confirmRestore = false },
                title = { Text(stringResource(R.string.restore_confirm_title)) },
                text = { Text(stringResource(R.string.restore_confirm_msg)) },
                confirmButton = {
                    TextButton(onClick = {
                        fadeSec = 0; settings.fadeSec = 0
                        normalize = false; settings.normalize = false
                        amoled = false; settings.amoled = false; AuroraMode.amoled = false
                        lightOn = false; settings.lightTheme = false; AuroraMode.light = false
                        hideRec = true; settings.hideRecordings = true
                        headsetPlay = false; settings.startOnHeadset = false
                        // الـ states المحلية (mono/balance) بترجع لقيمها من الـ settings عند إعادة فتح الشاشة
                        settings.mono = false; StereoState.mono = false
                        settings.balance = 0f; StereoState.balance = 0f
                        onMinDur(30)
                        confirmRestore = false
                        settingsDialog = false
                    }) { Text(stringResource(R.string.restore)) }
                },
                dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
    if (newPlaylist) NameDialog(stringResource(R.string.new_playlist), stringResource(R.string.create), onConfirm = { n -> store.createPlaylist(n); newPlaylist = false }, onDismiss = { newPlaylist = false })
}

/** زرار ترتيب تابات Artists / Albums: بالاسم أو الأكتر أغاني. */
@Composable
internal fun GroupSortChip(sort: GroupSort, onSort: (GroupSort) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.padding(bottom = 8.dp)) {
        ActionChip(stringResource(R.string.sort_by), Icons.Rounded.Sort, Modifier.widthIn(min = 150.dp)) { menu = true }
    }
    if (menu) {
        val opts = listOf(GroupSort.NAME to R.string.sort_name, GroupSort.COUNT to R.string.sort_count)
        ActionSheet(
            onDismiss = { menu = false },
            actions = opts.map { (sv, label) -> SheetAction(Icons.Rounded.Sort, stringResource(label), selected = sv == sort) { onSort(sv) } },
        )
    }
}

/** سطر الألبوم الفرعي: "الفنان · السنة · N songs" (السنة لو معروفة، و"Various artists" لو الألبوم فيه أكتر من فنان). */
@Composable
internal fun albumSubtitle(tracks: List<Track>): String {
    val various = stringResource(R.string.various_artists)
    val artist = albumArtistLabel(tracks.map { it.albumArtist }, tracks.map { it.artist }, various)
    val year = albumYear(tracks.map { it.year })
    return if (year > 0) stringResource(R.string.album_sub_year, artist, year, tracks.size)
    else stringResource(R.string.album_sub, artist, tracks.size)
}

/** حالة "مفيش نتائج" للبحث، مع زرار يمسح البحث. */
@Composable
internal fun NoResults(query: String, onClear: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.glass(Aurora.rLg).padding(horizontal = 28.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.SearchOff, null, tint = Aurora.Sub.copy(alpha = .7f), modifier = Modifier.size(48.dp))
            Text(stringResource(R.string.no_results_for, query), color = Aurora.Sub, fontSize = ZestSize.title, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = onClear) { Text(stringResource(R.string.clear_search), color = Aurora.Accent) }
        }
    }
}

/** ترحيب للمكتبة الفاضية أو لو الإذن لسه ما اتدّاش: خطوات واضحة + زرار الإجراء المناسب (إذن / فتح إعدادات التطبيق / تحديث). */
@Composable
internal fun WelcomeCard(needsPermission: Boolean, onGrant: () -> Unit, onRefresh: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(
        Modifier.padding(horizontal = 8.dp).glass(Aurora.rLg).padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Rounded.LibraryMusic, null, tint = Aurora.Accent, modifier = Modifier.size(44.dp))
        Text(stringResource(R.string.welcome_title), color = Aurora.Text, fontSize = ZestSize.display, fontWeight = FontWeight.Bold)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                R.string.welcome_step_allow, R.string.welcome_step_files, R.string.welcome_step_refresh,
            ).forEachIndexed { i, res ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val done = i == 0 && !needsPermission
                    Box(
                        Modifier.size(26.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (done) Aurora.Accent else Aurora.Accent.copy(alpha = .22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        else Text("${i + 1}", color = Aurora.Text, fontSize = ZestSize.body, fontWeight = FontWeight.Bold)
                    }
                    Text(stringResource(res), color = Aurora.Sub, fontSize = ZestSize.body, modifier = Modifier.weight(1f))
                }
            }
        }
        if (needsPermission) {
            Button(onGrant) { Text(stringResource(R.string.allow)) }
            Text(stringResource(R.string.welcome_denied_hint), color = Aurora.Sub, fontSize = ZestSize.caption, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = {
                runCatching {
                    ctx.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }) { Text(stringResource(R.string.welcome_open_settings), color = Aurora.Accent) }
        } else {
            Button(onRefresh) { Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp)); Text(stringResource(R.string.refresh), modifier = Modifier.padding(start = 8.dp)) }
        }
    }
}
