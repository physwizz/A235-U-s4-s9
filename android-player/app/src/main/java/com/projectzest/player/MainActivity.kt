package com.projectzest.player

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.coroutines.cancellation.CancellationException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    companion object {
        /** الـ widget والـ tile بيفتحوا التطبيق بالـ extra ده عشان يكمّل التشغيل من آخر طابور. */
        const val EXTRA_AUTOPLAY = "com.projectzest.player.AUTOPLAY"

        /** إجراءات الـ app shortcuts (ضغطة مطوّلة على الأيقونة). */
        const val ACTION_RESUME = "com.projectzest.player.action.RESUME"
        const val ACTION_SHUFFLE_ALL = "com.projectzest.player.action.SHUFFLE_ALL"
        const val ACTION_SHUFFLE_FAVORITES = "com.projectzest.player.action.SHUFFLE_FAVORITES"
        const val ACTION_PLAY_RECENT = "com.projectzest.player.action.PLAY_RECENT"
        const val EXTRA_TRACK_ID = "com.projectzest.player.TRACK_ID"
    }

    private val audioPerm: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    private val store by lazy { Store(applicationContext) }
    private val playback by lazy { Playback(applicationContext) }
    private val settings by lazy { PlayerSettings(applicationContext) }
    private var minDurSec by mutableIntStateOf(30)
    private var excluded by mutableStateOf<Set<String>>(emptySet())

    /** بيزيد لما MediaStore يتغيّر (أغنية اتنزّلت/اتمسحت) أو لما المستخدم يدوس تحديث، فالمكتبة تتحمّل تاني. */
    private var libTick by mutableIntStateOf(0)
    private val libObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { libTick++ }
    }

    private fun displayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null }

    private fun handleView(i: android.content.Intent?) {
        val uri = i?.data ?: return
        if (i.action != android.content.Intent.ACTION_VIEW) return
        i.action = null   // عشان إعادة إنشاء الـ activity ما تشغّلش الملف تاني
        val title = displayName(uri)?.substringBeforeLast('.') ?: getString(R.string.unknown_title)
        playback.openExternal(Track(-1L, title, "", "", 0, 0, uri))
    }

    private fun handleAutoplay(i: android.content.Intent?) {
        if (i?.getBooleanExtra(EXTRA_AUTOPLAY, false) == true) {
            i.removeExtra(EXTRA_AUTOPLAY)   // عشان إعادة إنشاء الـ activity ما تشغّلش تاني
            playback.requestAutoplay()
        }
    }

    /** أمر من shortcut / widget / tile لسه مستني المكتبة تتحمّل. */
    private var pendingCommand: ((List<Track>) -> Unit)? = null

    private fun withLibrary(command: (List<Track>) -> Unit) {
        val lib = PlayerBus.state.value.library
        if (lib.isNotEmpty()) command(lib) else pendingCommand = command
    }

    private fun handleShortcut(i: android.content.Intent?) {
        val action = i?.action ?: return
        when (action) {
            ACTION_RESUME -> playback.requestAutoplay()
            ACTION_SHUFFLE_ALL -> withLibrary { playback.playShuffledWhenReady(it) }
            ACTION_SHUFFLE_FAVORITES -> withLibrary { lib ->
                val fav = FavoritesAccess(applicationContext).ids().toSet()
                val list = lib.filter { it.id in fav }
                if (list.isEmpty()) android.widget.Toast.makeText(this, R.string.no_favorites_yet, android.widget.Toast.LENGTH_SHORT).show()
                else playback.playShuffledWhenReady(list)
            }
            ACTION_PLAY_RECENT -> {
                val id = i.getLongExtra(EXTRA_TRACK_ID, -1L)
                withLibrary { lib ->
                    val byId = lib.associateBy { it.id }
                    val list = PlayHistory(applicationContext).ids().mapNotNull { byId[it] }
                    val start = list.indexOfFirst { it.id == id }
                    if (start >= 0) playback.playWhenReady(list, start)
                }
            }
            else -> return
        }
        i.action = null   // عشان إعادة إنشاء الـ activity ما تشغّلش تاني
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcut(intent)
        handleAutoplay(intent)
        handleView(intent)
    }

    /** التطبيق ظاهر؟ (الثيم المتحرك بيقف في الخلفية عشان البطارية). */
    private var appVisible by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        appVisible = true
        playback.connect()
        contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, libObserver)
    }

    override fun onStop() {
        appVisible = false
        contentResolver.unregisterContentObserver(libObserver)
        playback.disconnect()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        minDurSec = settings.minDurationSec
        AuroraMode.amoled = settings.amoled
        AuroraMode.theme = settings.colorTheme
        AuroraMode.light = settings.lightTheme
        AuroraMode.followSystem = settings.followSystem
        if (settings.followSystem) {
            val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            AuroraMode.light = !night
            AuroraMode.amoled = false
        }
        AuroraMode.dynamicColor = settings.dynamicColor
        AuroraMode.coverTheme = settings.coverTheme
        AuroraMode.animatedTheme = settings.animatedTheme
        UiPrefs.locatePill = settings.locatePill
        UiPrefs.deleteAction = settings.deleteAction
        excluded = settings.excludedFolders
        handleShortcut(intent)
        handleAutoplay(intent)
        handleView(intent)
        setContent {
            ZestTheme {
                // لون أيقونات الـ status/navigation bar حسب ثيم التطبيق مش ثيم النظام (قبل كده كانت بتختفي لو الاتنين مختلفين)
                val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
                LaunchedEffect(AuroraMode.followSystem, sysDark) {
                    if (AuroraMode.followSystem) { AuroraMode.light = !sysDark; AuroraMode.amoled = false }
                }
                val lightTheme = AuroraMode.light
                DisposableEffect(lightTheme) {
                    val transparent = android.graphics.Color.TRANSPARENT
                    enableEdgeToEdge(
                        statusBarStyle = if (lightTheme) SystemBarStyle.light(transparent, transparent) else SystemBarStyle.dark(transparent),
                        navigationBarStyle = if (lightTheme) SystemBarStyle.light(transparent, transparent) else SystemBarStyle.dark(transparent),
                    )
                    onDispose { }
                }
                val ui by PlayerBus.state.collectAsState()
                // ثيم الغلاف: لون الأغنية الشغالة بيحدّد ألوان التطبيق، ويتغيّر مع كل أغنية
                val coverTint = rememberArtTint(ui.current)
                LaunchedEffect(coverTint, AuroraMode.coverTheme) { AuroraMode.applyCover(coverTint) }
                // الثيم المتحرك: بيحترم إعداد "إزالة الأنيميشن" في النظام
                val reduceMotion = rememberReduceMotion()
                AuroraPulseDriver(active = AuroraMode.animatedTheme && ui.playing && appVisible && !reduceMotion)
                val sleepEndsAt by SleepTimer.endsAt.collectAsState()
                var sleepRemaining by remember { mutableStateOf<Long?>(null) }
                var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(this, audioPerm) == PackageManager.PERMISSION_GRANTED) }
                var screen by remember { mutableStateOf(Screen.LIBRARY) }
                val lib = androidx.compose.runtime.saveable.rememberSaveable(saver = LibStateSaver) { LibState().also { l ->
                    l.durFilter = settings.durFilter; l.fmtFilter = settings.fmtFilter; LibTab.entries.firstOrNull { it.name == settings.lastTab }?.let { l.tab = it; if (it in LIBRARY_TABS) l.libraryTab = it } } }
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result: Map<String, Boolean> ->
                    granted = result.getOrElse(audioPerm) { false }
                }
                val request = { ask.launch(if (Build.VERSION.SDK_INT >= 33) arrayOf(audioPerm, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(audioPerm)) }

                // تحميل المكتبة (ويتعاد مع كل تغيير في MediaStore، مع debounce لأن الإشعارات بتيجي بالدستة)
                LaunchedEffect(granted, libTick, minDurSec, excluded) {
                    if (!granted) return@LaunchedEffect
                    if (libTick > 0) delay(1500)
                    val tracks = withContext(Dispatchers.IO) {
                        loadTracks(contentResolver, getString(R.string.unknown_title), getString(R.string.unknown_artist), getString(R.string.unknown_album), minDurationMs = minDurSec * 1000L, excluded = excluded, allAudio = settings.allAudio)
                    }
                    store.sync(tracks)   // لو الـ ids اتغيّرت بعد إعادة فحص الوسائط نرجّع القوائم بالمسار
                    playback.setLibrary(tracks)
                    if (tracks.isNotEmpty()) pendingCommand?.let { pendingCommand = null; it(tracks) }
                }

                // العدّاد التنازلي لمؤقّت النوم
                LaunchedEffect(sleepEndsAt) {
                    val end = sleepEndsAt
                    if (end == null) { sleepRemaining = null; return@LaunchedEffect }
                    while (true) {
                        val left = end - SystemClock.elapsedRealtime()
                        if (left <= 0) { sleepRemaining = null; break }
                        sleepRemaining = left
                        delay(1000)
                    }
                }

                // رجوع تنبّئي (Android 14+): شاشة التشغيل بتصغّر مع سحبة الرجوع وبعدين تنزل للمكتبة. الطابور رجوع عادي.
                var backProgress by remember { mutableFloatStateOf(0f) }
                PredictiveBackHandler(enabled = screen == Screen.NOW) { progress ->
                    try {
                        progress.collect { e -> backProgress = e.progress }
                        screen = Screen.LIBRARY
                    } catch (e: CancellationException) {
                        backProgress = 0f
                    }
                }
                BackHandler(screen == Screen.QUEUE) { screen = Screen.NOW }
                // بنسيب التصغير شغّال لحد ما أنيميشن الخروج يخلص، وبعدين نرجّعه 1
                LaunchedEffect(screen) {
                    if (screen != Screen.NOW && backProgress != 0f) {
                        delay(400)
                        backProgress = 0f
                    }
                }
                BackHandler(screen == Screen.LIBRARY && lib.detail != null) { lib.detail = null }
                // الرجوع بيقفل البحث ويمسح النص الأول، وبعدها بس يخرج من المكتبة
                BackHandler(screen == Screen.LIBRARY && lib.detail == null && (lib.searchOpen || lib.query.isNotEmpty())) {
                    lib.query = ""
                    lib.searchOpen = false
                }

                // تصدير/استيراد M3U (من غير صلاحيات: بيستخدم منتقي الملفات بتاع النظام)
                val scope = rememberCoroutineScope()

                // Snackbar للتراجع (Undo) بعد حذف من الطابور
                val snack = remember { SnackbarHostState() }
                val showUndo: (String, () -> Unit) -> Unit = { msg, undo ->
                    scope.launch {
                        snack.currentSnackbarData?.dismiss()
                        val r = snack.showSnackbar(msg, getString(R.string.undo), duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) undo()
                    }
                }
                val say: (String) -> Unit = { msg ->
                    scope.launch {
                        snack.currentSnackbarData?.dismiss()
                        snack.showSnackbar(msg, duration = SnackbarDuration.Short)
                    }
                }
                // باقي الشاشات بتعرض رسايلها عن طريق ZestMsg (Snackbar موحّد بدل Toast)
                DisposableEffect(Unit) {
                    ZestMsg.say = say
                    ZestMsg.undo = showUndo
                    onDispose { ZestMsg.say = null; ZestMsg.undo = null }
                }
                var pendingM3u by remember { mutableStateOf<String?>(null) }
                val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri: Uri? ->
                    val text = pendingM3u
                    pendingM3u = null
                    if (uri != null && text != null) scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            try { contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null } catch (e: Exception) { false }
                        }
                        say(getString(if (ok) R.string.m3u_exported else R.string.m3u_failed))
                    }
                }
                val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                    if (uri != null) scope.launch {
                        val read = withContext(Dispatchers.IO) {
                            try {
                                val txt = contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
                                txt to displayName(uri)
                            } catch (e: Exception) { null to null }
                        }
                        val text = read.first
                        if (text == null) {
                            say(getString(R.string.m3u_failed))
                            return@launch
                        }
                        val (ids, missed) = matchM3u(parseM3u(text), PlayerBus.state.value.library.map { it.m3u() })
                        if (ids.isEmpty()) {
                            say(getString(R.string.m3u_nothing_matched))
                            return@launch
                        }
                        store.importPlaylist((read.second ?: "Playlist").substringBeforeLast('.'), ids)
                        say(getString(R.string.m3u_imported, ids.size, missed))
                    }
                }

                // مسح أغنية من الجهاز: أندرويد 11+ createDeleteRequest، 10 RecoverableSecurityException، 9- صلاحية WRITE
                var deletingId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
                val finishDelete = { id: Long ->
                    playback.removeTrack(id)
                    deletingId = null
                    say(getString(R.string.song_deleted))
                    libTick++
                }
                val failDelete = {
                    deletingId = null
                    say(getString(R.string.delete_failed))
                }
                lateinit var runDelete: (Long) -> Unit
                val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
                    val id = deletingId ?: return@rememberLauncherForActivityResult
                    if (r.resultCode != android.app.Activity.RESULT_OK) { deletingId = null; return@rememberLauncherForActivityResult }
                    // أندرويد 11+: النظام مسح الملف بنفسه. أندرويد 10: لازم نعيد المسح بعد ما المستخدم وافق.
                    if (Build.VERSION.SDK_INT >= 30) finishDelete(id) else runDelete(id)
                }
                val writePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
                    val id = deletingId
                    if (id != null) { if (ok) runDelete(id) else failDelete() }
                }
                runDelete = { id: Long ->
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    deletingId = id
                    try {
                        if (Build.VERSION.SDK_INT >= 30) {
                            val pi = MediaStore.createDeleteRequest(contentResolver, listOf(uri))
                            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                        } else if (contentResolver.delete(uri, null, null) > 0) finishDelete(id) else failDelete()
                    } catch (e: SecurityException) {
                        if (Build.VERSION.SDK_INT == 29 && e is RecoverableSecurityException) {
                            deleteLauncher.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                        } else if (Build.VERSION.SDK_INT < 29 &&
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                            writePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else failDelete()
                    } catch (e: Exception) { failDelete() }
                }

                val act = LibActions(
                    play = { list, i -> playback.play(list, i); screen = Screen.NOW },
                    playShuffled = { list -> playback.playShuffled(list); screen = Screen.NOW },
                    playNext = { t -> if (playback.playNext(t)) say(getString(R.string.will_play_next)) },
                    addToQueue = { t -> if (playback.addToQueue(t)) say(getString(R.string.added_to_queue)) },
                    addAllToQueue = { list ->
                        playback.addAllToQueue(list)
                        say(getString(R.string.added_n_to_queue, list.size))
                    },
                    openDetail = { d -> lib.detail = d; screen = Screen.LIBRARY },
                    showUndo = showUndo,
                    deleteTrack = { t -> if (t.id >= 0) runDelete(t.id) },
                )

                Box(Modifier.fillMaxSize()) {
                    val shown = when {
                        screen == Screen.NOW && ui.current != null -> Screen.NOW
                        screen == Screen.QUEUE && ui.current != null -> Screen.QUEUE
                        else -> Screen.LIBRARY
                    }
                    SharedCoverHost {
                    AnimatedContent(
                        targetState = shown,
                        transitionSpec = {
                            val up = targetState.ordinal > initialState.ordinal
                            val enter = if (up) slideInVertically(tween(320)) { it / 5 } + fadeIn(tween(260)) else fadeIn(tween(240))
                            val exit = if (up) fadeOut(tween(220)) else slideOutVertically(tween(300)) { it / 5 } + fadeOut(tween(260))
                            // الشاشة الأعلى ترتيبًا دايمًا فوق (الطالعة بتغطّي، والنازلة بتنزل فوق اللي تحتها)
                            ContentTransform(enter, exit, targetContentZIndex = targetState.ordinal.toFloat())
                        },
                        label = "screens",
                    ) { which ->
                    AnimScopeProvider(this) {
                    when (which) {
                        Screen.NOW -> Box(Modifier.fillMaxSize().graphicsLayer { val sc = 1f - 0.08f * backProgress; scaleX = sc; scaleY = sc }) { NowPlayingScreen(
                            ui, store, sleepRemaining,
                            onBack = { screen = Screen.LIBRARY },
                            onQueue = { screen = Screen.QUEUE },
                            onToggle = { playback.toggle() },
                            onNext = { playback.next() },
                            onPrevItem = { playback.prevItem() }, onPrev = { playback.prev() },
                            onSeek = { p -> playback.seekTo(p) },
                            onShuffle = { playback.toggleShuffle() },
                            onRepeat = { playback.cycleRepeat() },
                            onSleep = { m -> when (m) { null -> SleepTimer.cancel(); -1 -> SleepTimer.startEndOfSong(); -2 -> SleepTimer.extend(10); else -> SleepTimer.start(m) } },
                            onSpeed = { sp -> playback.setSpeed(sp) },
                            onSkipSilence = { playback.toggleSkipSilence() },
                            onAb = { playback.cycleAb() },
                            onSeekBy = { d -> playback.seekBy(d) },
                            onJump = { i -> playback.jumpTo(i) },
                            showRemainingInit = settings.showRemaining,
                            onShowRemaining = { settings.showRemaining = it },
                        ) }
                        Screen.QUEUE -> QueueScreen(
                            ui,
                            onBack = { screen = Screen.NOW },
                            onJump = { i -> playback.jumpTo(i) },
                            onRemove = { i ->
                                val t = PlayerBus.state.value.queue.getOrNull(i)
                                if (t != null && playback.removeAt(i)) showUndo(getString(R.string.removed_from_queue, t.title)) { playback.insertAt(i, listOf(t)) }
                            },
                            onToggle = { playback.toggle() },
                            onPlayNext = { i -> if (playback.moveToPlayNext(i)) say(getString(R.string.will_play_next)) },
                            onMove = { from, to -> playback.move(from, to) },
                            onShuffleRest = { playback.shuffleRest() },
                            onRemovePlayed = {
                                val st = PlayerBus.state.value
                                val played = st.queue.take(st.index.coerceAtLeast(0))
                                if (played.isNotEmpty() && playback.removePlayed() > 0) showUndo(getString(R.string.removed_n_played, played.size)) { playback.insertAt(0, played) }
                            },
                            onClear = {
                                val st = PlayerBus.state.value
                                val snapshot = st.queue
                                val idx = st.index
                                val pos = PlayerBus.position.value
                                playback.clearQueue()
                                screen = Screen.LIBRARY
                                if (snapshot.isNotEmpty()) showUndo(getString(R.string.queue_cleared)) { playback.restoreQueue(snapshot, idx, pos) }
                            },
                            onSave = {
                                val ids = PlayerBus.state.value.queue.map { it.id }.filter { it >= 0 }
                                if (ids.isEmpty()) say(getString(R.string.nothing_here))
                                else {
                                    val stamp = java.text.SimpleDateFormat("d/M HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                                    val name = store.importPlaylist(getString(R.string.queue) + " " + stamp, ids)
                                    say(getString(R.string.queue_saved, name))
                                }
                            },
                        )
                        Screen.LIBRARY -> LibraryScreen(
                            ui, store, lib, granted, onGrant = { request() }, act = act,
                            onOpenNow = { screen = Screen.NOW }, onToggle = { playback.toggle() },
                            onPrev = { playback.prev() }, onNext = { playback.next() }, onRefresh = { libTick++ },
                            settings = settings,
                            minDurSec = minDurSec, onMinDur = { sec -> settings.minDurationSec = sec; minDurSec = sec },
                            excluded = excluded,
                            onExclude = { f -> excluded = (excluded + f).also { settings.excludedFolders = it } },
                            onInclude = { f -> excluded = (excluded - f).also { settings.excludedFolders = it } },
                            onExport = { name, list ->
                                pendingM3u = buildM3u(list.map { it.m3u() })
                                exportLauncher.launch(safeFileName(name) + ".m3u")
                            },
                            onImport = { importLauncher.launch(arrayOf("*/*")) },
                        )
                    }
                    }
                    }
                    }
                    SnackbarHost(
                        snack,
                        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = snackBottomPad(
                            screen = screen,
                            hasMini = ui.current != null,
                            hasNav = granted && ui.library.isNotEmpty() && lib.detail == null,
                        )),
                    ) { data ->
                        Snackbar(data, containerColor = Color(0xFF1E2140), contentColor = Aurora.DarkText, actionColor = Aurora.DarkAccent)
                    }
                }
            }
        }
    }
}
