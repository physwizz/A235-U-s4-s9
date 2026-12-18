package com.projectzest.player

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import kotlin.math.abs
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch

// ───────────────────────── Now Playing ─────────────────────────

/** سحب لتحت (أكتر من ~80dp) على المنطقة دي = إغلاق شاشة التشغيل. */
internal fun Modifier.swipeDownToClose(onClose: () -> Unit): Modifier = pointerInput(Unit) {
    var total = 0f
    val threshold = 80.dp.toPx()
    detectVerticalDragGestures(
        onDragStart = { total = 0f },
        onVerticalDrag = { change, dy -> change.consume(); total += dy },
        onDragEnd = { if (total > threshold) onClose() },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    ui: PlayerUi, store: Store, sleepRemainingMs: Long?, onBack: () -> Unit, onQueue: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit,
    onPrev: () -> Unit, onSeek: (Long) -> Unit, onShuffle: () -> Unit, onRepeat: () -> Unit, onSleep: (Int?) -> Unit,
    onSpeed: (Float) -> Unit, onSkipSilence: () -> Unit, onAb: () -> Unit, onSeekBy: (Long) -> Unit = {},
    onJump: (Int) -> Unit = {}, onPrevItem: () -> Unit = onPrev,
    showRemainingInit: Boolean = false, onShowRemaining: (Boolean) -> Unit = {},
) {
    val t = ui.current ?: return
    val fav = t.id in store.favorites
    var sleepDialog by remember { mutableStateOf(false) }
    var showRemaining by remember { mutableStateOf(showRemainingInit) }
    // إبقاء الشاشة شغّالة أثناء شاشة التشغيل بس (بيتشال أول ما نخرج منها)
    var screenOn by remember { mutableStateOf(false) }
    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(screenOn) {
        hostView.keepScreenOn = screenOn
        onDispose { hostView.keepScreenOn = false }
    }
    val sleepEos by SleepTimer.endOfSong.collectAsState()
    var speedDialog by remember { mutableStateOf(false) }
    var eqDialog by remember { mutableStateOf(false) }
    var toolsSheet by remember { mutableStateOf(false) }
    val eqInfo by EqualizerHub.info.collectAsState()
    val eqOn by EqualizerHub.enabled.collectAsState()
    val dur = (if (ui.durationMs > 0) ui.durationMs else t.durationMs).coerceAtLeast(1)
    val tint = rememberTrackTint(t)
    // لون أفتح للتحكم والموجة على الخلفية الغامقة
    val accent = (tint ?: Aurora.Accent).let { if (AuroraMode.light) it else androidx.compose.ui.graphics.lerp(it, Color.White, .2f) }
    // إيماءات الغلاف: تلميح ترجيع/تقديم (اتجاه + وقت عشان الضغطتين المتتاليتين يجددوه)، وتحكّم في الصوت
    var flash by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    LaunchedEffect(flash) { if (flash != null) { delay(650); flash = null } }
    val audio = (androidx.compose.ui.platform.LocalContext.current.getSystemService(android.content.Context.AUDIO_SERVICE)) as? android.media.AudioManager
    var volPct by remember { mutableStateOf<Int?>(null) }
    var volActive by remember { mutableStateOf(false) }
    LaunchedEffect(volPct, volActive) { if (volPct != null && !volActive) { delay(800); volPct = null } }
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val appSettings = remember(appCtx) { PlayerSettings(appCtx) }
    // كارت تلميح الإيماءات: بيظهر مرة واحدة بس في عمر التطبيق (بيتقفل بالضغط أو بعد 7 ثواني)
    var showGestureHint by remember { mutableStateOf(!appSettings.gestureHintSeen) }
    val dismissCoach = { showGestureHint = false; appSettings.gestureHintSeen = true }
    LaunchedEffect(showGestureHint) {
        if (showGestureHint) {
            delay(7000)
            dismissCoach()
        }
    }
    var lyricLines by remember(t.id) { mutableStateOf<List<LyricLine>?>(null) }
    var lyricsReload by remember { mutableStateOf(0) }
    val lrcScope = rememberCoroutineScope()
    LaunchedEffect(t.id, lyricsReload) {
        lyricLines = withContext(Dispatchers.IO) { loadLyrics(appCtx, t, appSettings.lyricsTree) }
    }
    val lrcPicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val track = t
            lrcScope.launch {
                val ok = withContext(Dispatchers.IO) { importLyricsFile(appCtx, track, uri) }
                if (ok) lyricsReload++
                else ZestMsg.show(appCtx, appCtx.getString(R.string.lyrics_import_failed))
            }
        }
    }
    val pagerState = rememberPagerState(pageCount = { 3 })
    val pageScope = rememberCoroutineScope()
    val goPage: (Int) -> Unit = { p -> pageScope.launch { pagerState.animateScrollToPage(p) } }
    val npStyle = appSettings.npStyle
    val spin = remember { androidx.compose.animation.core.Animatable(0f) }
    val reduceMotion = rememberReduceMotion()
    LaunchedEffect(ui.playing, npStyle, reduceMotion) {
        if (npStyle == 1 && ui.playing && !reduceMotion) while (true) {
            spin.animateTo(spin.value + 360f, androidx.compose.animation.core.tween(14_000, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    AuroraBackground(tint) {
        if (npStyle == 2) {
            ArtBox(t, 640, 96.dp, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(AuroraTone.base.copy(alpha = .62f)))
        }
        // طبقة لون من أعلى الشاشة بلون الغلاف (بتتغيّر بنعومة مع تغيّر الأغنية)
        val washColor by androidx.compose.animation.animateColorAsState(tint ?: Aurora.Accent, androidx.compose.animation.core.tween(700), label = "npWash")
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to washColor.copy(alpha = if (AuroraMode.light) .20f else .36f),
                        .6f to Color.Transparent,
                    ),
                )
            },
        )
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
        // الشاشة العادية: كل حاجة ثابتة والغلاف بياخد المساحة الباقية. القصيرة جدًا (landscape/split) بس هي اللي بتعمل scroll
        val fits = maxHeight >= 600.dp
        val page = rememberScrollState()
        // شاشة عريضة (تابلت / فولد / landscape كبير): الغلاف على جنب وأدوات التحكم على الجنب التاني
        val wide = maxWidth >= 720.dp
        val car = appSettings.carMode
        val coverPart: @Composable ColumnScope.() -> Unit = {
            // الغلاف: سحب شمال = التالي، يمين = السابق | سحب لتحت = إغلاق | سحب رأسي في ربعه اليمين = الصوت
            // ضغطتين: ثلث شمال -10 ثانية، ثلث يمين +10 ثانية، النص مفضّلة
            val sPrev = stringResource(R.string.previous)
            val sNext = stringResource(R.string.next)
            val sRewind = stringResource(R.string.a11y_rewind)
            val sForward = stringResource(R.string.a11y_forward)
            val sVolUp = stringResource(R.string.a11y_volume_up)
            val sVolDown = stringResource(R.string.a11y_volume_down)
            val sFavAction = stringResource(if (fav) R.string.remove_from_favorites else R.string.add_to_favorites)
            val coverDesc = t.title + " — " + t.artist
            // كل إيماءة ليها إجراء بديل لـ TalkBack / Switch Access (قايمة Actions على الغلاف)
            val coverActions = listOf(
                CustomAccessibilityAction(sPrev) { onPrev(); true },
                CustomAccessibilityAction(sNext) { onNext(); true },
                CustomAccessibilityAction(sRewind) { onSeekBy(-10_000L); true },
                CustomAccessibilityAction(sForward) { onSeekBy(10_000L); true },
                CustomAccessibilityAction(sVolUp) { audio?.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI); true },
                CustomAccessibilityAction(sVolDown) { audio?.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI); true },
                CustomAccessibilityAction(sFavAction) { toggleFavWithUndo(appCtx, store, t.id); true },
            )
            // الكاروسيل: أطراف غلاف السابق/التالي، والسحب الأفقي على الغلاف بيغيّر الأغنية.
            // في الـ shuffle الجيران مش معروفين فبيظهر طرف باهت من غير غلاف.
            val prevIndex = prevUpIndex(ui.index, ui.queue.size, ui.shuffle, ui.repeat)
            val nextIndex = nextUpIndex(ui.index, ui.queue.size, ui.shuffle, ui.repeat)
            val unknownSides = ui.shuffle && ui.queue.size > 1
            val dragX = remember { androidx.compose.animation.core.Animatable(0f) }
            val coverWidth = if (car) .82f else .74f
            Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth().then(if (fits || wide) Modifier.weight(1f) else Modifier.aspectRatio(1f))) {
                // على صفحة الغلاف السحب الأفقي للأغاني، والصفحات التانية بتتفتح من التابات
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = pagerState.settledPage != 0) { page ->
                    when (page) {
                        1 -> LyricsPage(lyricLines, onSeekTo = { ms -> onSeek(ms) }, onImport = { lrcPicker.launch(arrayOf("*/*")) })
                        2 -> QueuePage(ui, onJump, onQueue)
                        else -> Box(Modifier.fillMaxSize().semantics(mergeDescendants = true) { contentDescription = coverDesc; customActions = coverActions }) {
                SpectrumBehind(active = ui.playing && appSettings.visualizer, accent = tint ?: Aurora.Accent, modifier = Modifier.matchParentSize().padding(8.dp))
                val round = npStyle == 1
                if (npStyle != 2) {
                    val shape = if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(Aurora.rArt)
                    // LTR ثابت: السابق على الشمال والتالي على اليمين، زي صف أزرار التحكم
                    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { translationX = dragX.value }, contentAlignment = Alignment.Center) {
                            // الغلاف مربع ومحكوم بالعرض والارتفاع المتاح
                            val cover = minOf(maxWidth * coverWidth, maxHeight)
                            val step = cover + 14.dp
                            val sideModifier = Modifier.width(cover).height(cover * .72f).clip(shape).alpha(.18f)
                            listOf(-1 to prevIndex, 1 to nextIndex).forEach { (side, index) ->
                                val neighbour = index?.let { ui.queue.getOrNull(it) }
                                val place = Modifier.offset(x = step * side.toFloat()).then(sideModifier)
                                if (neighbour != null) ArtBox(neighbour, 320, 48.dp, place)
                                else if (unknownSides) Box(place.background(Aurora.Art))
                            }
                            if (round) {
                                Box(Modifier.size(cover).graphicsLayer { rotationZ = spin.value % 360f }, contentAlignment = Alignment.Center) {
                                    ArtBox(t, 640, 96.dp, Modifier.coverShared().fillMaxSize().clip(shape).border(14.dp, Color.Black.copy(alpha = .85f), shape))
                                    Box(Modifier.size(44.dp).clip(shape).background(AuroraTone.base).border(6.dp, Color.Black, shape))
                                }
                            } else {
                                ArtBox(t, 640, 96.dp, Modifier.size(cover).coverShared().artGlow(Aurora.rArt, 36.dp, tint).glass(Aurora.rArt))
                            }
                        }
                    }
                }
                Box(
                    Modifier.matchParentSize()
                        .pointerInput(t.id) {
                            detectTapGestures(onDoubleTap = { off ->
                                when (seekZone(off.x, size.width.toFloat())) {
                                    SeekZone.BACK -> { onSeekBy(-10_000L); flash = -1 to System.nanoTime() }
                                    SeekZone.FORWARD -> { onSeekBy(10_000L); flash = 1 to System.nanoTime() }
                                    SeekZone.FAVORITE -> toggleFavWithUndo(appCtx, store, t.id)
                                }
                            })
                        }
                        .pointerInput(Unit) {
                            var total = 0f
                            var volume = false
                            var startVol = 0
                            val closeAt = 80.dp.toPx()
                            detectVerticalDragGestures(
                                onDragStart = { off ->
                                    total = 0f
                                    volume = audio != null && isVolumeZone(off.x, size.width.toFloat())
                                    if (volume && audio != null) {
                                        startVol = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                                        volActive = true
                                        volPct = volumePercent(startVol, audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC))
                                    }
                                },
                                onVerticalDrag = { change, dy ->
                                    change.consume()
                                    total += dy
                                    if (volume && audio != null) {
                                        val max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                                        val v = volumeFromDrag(startVol, max, total, size.height.toFloat())
                                        if (v != audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)) {
                                            try { audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, v, 0) } catch (e: SecurityException) { /* مسموح عادةً للموسيقى */ }
                                        }
                                        volPct = volumePercent(v, max)
                                    }
                                },
                                onDragEnd = {
                                    volActive = false
                                    if (!volume && total > closeAt) onBack()
                                },
                                onDragCancel = { volActive = false },
                            )
                        }
                        .pointerInput(t.id, prevIndex) {
                            val settle: () -> Unit = { pageScope.launch { dragX.animateTo(0f) } }
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dx ->
                                    change.consume()
                                    pageScope.launch { dragX.snapTo(dragX.value + dx) }
                                },
                                onDragEnd = {
                                    val limit = size.width * .2f
                                    // لو فيه أغنية قبلها ظاهرة، السحب بيروح ليها (مش بيعيد الحالية من الأول)
                                    if (dragX.value > limit) { if (prevIndex != null) onPrevItem() else onPrev() }
                                    else if (dragX.value < -limit) onNext()
                                    settle()
                                },
                                onDragCancel = settle,
                            )
                        },
                )
                flash?.first?.let { dir ->
                    Row(
                        Modifier.align(if (dir < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(20.dp).glass(Aurora.rPill).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (dir < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10, if (dir < 0) sRewind else sForward, tint = Aurora.Text, modifier = Modifier.size(28.dp))
                    }
                }
                volPct?.let { p ->
                    Column(
                        Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).glass(Aurora.rPill).padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(if (p == 0) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, stringResource(R.string.volume), tint = Aurora.Text, modifier = Modifier.size(22.dp))
                        Text("$p%", color = Aurora.Text, fontSize = ZestSize.display, fontWeight = FontWeight.Bold)
                    }
                }
                // تلميح الإيماءات (مرة واحدة بس)
                if (showGestureHint && flash == null && volPct == null) {
                    GestureCoach(onDismiss = dismissCoach, modifier = Modifier.align(Alignment.Center))
                }
                        }
                    }
                }
            }
            NpPageTabs(pagerState.currentPage, goPage)
        }
        val controlsPart: @Composable ColumnScope.() -> Unit = {
            val favHaptic = rememberHaptic()
            val beat = remember(t.id) { androidx.compose.animation.core.Animatable(1f) }
            var wasFav by remember(t.id) { mutableStateOf(fav) }
            LaunchedEffect(t.id, fav) {
                if (fav && !wasFav) {
                    beat.animateTo(1.2f, androidx.compose.animation.core.tween(120))
                    beat.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .4f))
                } else beat.snapTo(1f)
                wasFav = fav
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).swipeDownToClose(onBack).swipeToSkip(onPrev, onNext)) {
                val nextLine = nextUpIndex(ui.index, ui.queue.size, ui.shuffle, ui.repeat)?.let { ni ->
                    stringResource(R.string.next_up, ui.queue[ni].title)
                }
                val copyCtx = androidx.compose.ui.platform.LocalContext.current
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                val copyHaptic = rememberHaptic()
                val copyLabel = stringResource(R.string.copy_title_label)
                val copiedMsg = stringResource(R.string.copied_to_clipboard)
                AnimatedTrackMeta(
                    t.title, t.artist, nextLine,
                    Modifier.fillMaxWidth().combinedClickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                        onLongClickLabel = copyLabel,
                        onLongClick = {
                            copyHaptic()
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(if (t.artist.isBlank()) t.title else t.title + " — " + t.artist))
                            ZestMsg.show(copyCtx, copiedMsg)
                        },
                    ),
                )
            }
            Box(Modifier.graphicsLayer { scaleX = beat.value; scaleY = beat.value }) {
                IconBtn(
                    if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    stringResource(if (fav) R.string.remove_from_favorites else R.string.add_to_favorites),
                    if (fav) Pink else Aurora.Sub,
                ) { favHaptic(); toggleFavWithUndo(appCtx, store, t.id) }
            }
            }
            SeekSection(
                trackId = t.id, uri = t.uri, trackDurationMs = t.durationMs, dur = dur, tint = accent, waveform = appSettings.waveform,
                showRemaining = showRemaining,
                onToggleRemaining = { showRemaining = !showRemaining; onShowRemaining(showRemaining) },
                onSeek = onSeek,
            )
            // صف التحكم دايمًا LTR: شفل / سابق / تشغيل / تالي / تكرار يفضلوا في مكانهم حتى في الواجهة العربي
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            val tapHaptic = rememberHaptic()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ActiveDot(ui.shuffle, accent) {
                    IconBtn(
                        Icons.Rounded.Shuffle, stringResource(R.string.shuffle), if (ui.shuffle) accent else Aurora.Sub,
                        stateDesc = stringResource(if (ui.shuffle) R.string.state_on else R.string.state_off),
                    ) { tapHaptic(); onShuffle() }
                }
                IconBtn(Icons.Rounded.SkipPrevious, stringResource(R.string.previous), Aurora.Text, if (car) 68.dp else 56.dp, if (car) 42.dp else 34.dp) { tapHaptic(); onPrev() }
                run {
                    val haptic = rememberHaptic()
                    PlayButton(ui.playing, if (car) 108 else 84, accent) { haptic(); onToggle() }
                }
                IconBtn(Icons.Rounded.SkipNext, stringResource(R.string.next), Aurora.Text, if (car) 68.dp else 56.dp, if (car) 42.dp else 34.dp) { tapHaptic(); onNext() }
                ActiveDot(ui.repeat != RepeatMode.OFF, accent) {
                    IconBtn(
                        if (ui.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        stringResource(R.string.repeat),
                        if (ui.repeat == RepeatMode.OFF) Aurora.Sub else accent,
                        stateDesc = stringResource(when (ui.repeat) { RepeatMode.OFF -> R.string.repeat_off; RepeatMode.ALL -> R.string.repeat_all; RepeatMode.ONE -> R.string.repeat_one }),
                    ) { tapHaptic(); onRepeat() }
                }
            }
            }
            if (sleepRemainingMs != null) {
                Text(
                    stringResource(R.string.sleep_left, formatTime(sleepRemainingMs)),
                    color = Aurora.Text, fontSize = ZestSize.body, fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(Aurora.rPill))
                        .background(Aurora.Accent.copy(alpha = .28f))
                        .clickable { sleepDialog = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        Column(
            Modifier.fillMaxSize().then(if (fits || wide) Modifier else Modifier.verticalScroll(page)).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth().swipeDownToClose(onBack), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.back), Aurora.Sub) { onBack() }
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.now_playing), color = Aurora.Sub, fontSize = ZestSize.body, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                IconBtn(Icons.Rounded.Tune, stringResource(R.string.tools), Aurora.Sub) { toolsSheet = true }
            }
            if (wide) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) { coverPart() }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    ) { controlsPart() }
                }
            } else {
                coverPart()
                controlsPart()
            }
        }
        }
    }
    if (toolsSheet) {
        ModalBottomSheet(onDismissRequest = { toolsSheet = false }, containerColor = AuroraTone.base) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.tools), color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.section)
                val ab = ui.ab
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val tools = buildList {
                    add(Tool(Icons.Rounded.Bedtime, if (sleepRemainingMs != null) stringResource(R.string.sleep_left, formatTime(sleepRemainingMs)) else if (sleepEos) stringResource(R.string.sleep_end_of_song) else stringResource(R.string.sleep_timer), sleepRemainingMs != null || sleepEos) { toolsSheet = false; sleepDialog = true })
                    add(Tool(Icons.Rounded.Speed, speedLabel(ui.speed), ui.speed != 1f || ui.skipSilence) { toolsSheet = false; speedDialog = true })
                    add(Tool(Icons.Rounded.Loop, when {
                        ab.active -> stringResource(R.string.ab_range, formatTime(ab.a), formatTime(ab.b))
                        ab.hasA -> stringResource(R.string.ab_set_b, formatTime(ab.a))
                        else -> stringResource(R.string.ab_repeat)
                    }, ab.hasA) { onAb() })
                    if (eqInfo != null) add(Tool(Icons.Rounded.Equalizer, stringResource(R.string.equalizer), eqOn) { toolsSheet = false; eqDialog = true })
                    add(Tool(Icons.Rounded.LightMode, stringResource(R.string.keep_screen_on), screenOn) { screenOn = !screenOn })
                    add(Tool(Icons.Rounded.Share, stringResource(R.string.share), false) {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, shareText(t.title, t.artist))
                        try { ctx.startActivity(android.content.Intent.createChooser(send, null)) } catch (e: Exception) { }
                    })
                }
                ToolGrid(tools)
            if (eqInfo != null) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        EqualizerHub.Preset.FLAT to stringResource(R.string.eq_p_flat),
                        EqualizerHub.Preset.BASS to stringResource(R.string.eq_p_bass),
                        EqualizerHub.Preset.VOCAL to stringResource(R.string.eq_p_vocal),
                        EqualizerHub.Preset.ROCK to stringResource(R.string.eq_p_rock),
                        EqualizerHub.Preset.TREBLE to stringResource(R.string.eq_p_treble),
                    ).forEach { (p, label) ->
                        Text(
                            label,
                            color = Aurora.Text,
                            fontSize = ZestSize.body,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(Aurora.rPill))
                                .background(AuroraTone.fill)
                                .border(1.dp, AuroraTone.edge, RoundedCornerShape(Aurora.rPill))
                                .clickable {
                                    EqualizerHub.setEnabled(true)
                                    EqualizerHub.applyPreset(p)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            }
        }
    }
    if (speedDialog) SpeedDialog(ui.speed, ui.skipSilence, onSpeed, onSkipSilence) { speedDialog = false }
    if (eqDialog) EqDialog { eqDialog = false }
    if (sleepDialog) {
        AlertDialog(
            onDismissRequest = { sleepDialog = false },
            title = { Text(stringResource(R.string.sleep_timer)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    listOf(5, 10, 15, 30, 45, 60, 90, 120).forEach { m ->
                        TextButton(onClick = { onSleep(m); sleepDialog = false }) { Text(stringResource(R.string.sleep_minutes, m)) }
                    }
                    if (sleepRemainingMs != null) TextButton(onClick = { onSleep(-2); sleepDialog = false }) { Text(stringResource(R.string.sleep_extend)) }
                    TextButton(onClick = { onSleep(-1); sleepDialog = false }) { Text(stringResource(R.string.sleep_end_of_song)) }
                    if (sleepRemainingMs != null || sleepEos) TextButton(onClick = { onSleep(null); sleepDialog = false }) { Text(stringResource(R.string.sleep_off)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { sleepDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** نقطة صغيرة تحت الزرار المفعّل. */
@Composable
private fun ActiveDot(active: Boolean, color: Color, button: @Composable () -> Unit) {
    Box(contentAlignment = Alignment.BottomCenter) {
        button()
        if (active) Box(Modifier.padding(bottom = 4.dp).size(5.dp).background(color, androidx.compose.foundation.shape.CircleShape))
    }
}

private class Tool(val icon: ImageVector, val label: String, val active: Boolean, val onClick: () -> Unit)

/** شبكة أدوات 3 أعمدة بمقاس موحّد. */
@Composable
private fun ToolGrid(tools: List<Tool>) {
    tools.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { tool ->
                val c = if (tool.active) Aurora.Accent else Aurora.Sub
                Column(
                    Modifier.weight(1f).heightIn(min = 88.dp).glass(Aurora.rMd).clickable(onClick = tool.onClick).padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(tool.icon, null, tint = c, modifier = Modifier.size(24.dp))
                    Text(tool.label, color = c, fontSize = ZestSize.caption, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun ToolChip(icon: ImageVector, label: String, active: Boolean, activeColor: Color = Aurora.Accent, text: String = label, onClick: () -> Unit) {
    Row(Modifier.glass(Aurora.rPill).clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (active) activeColor else Aurora.Sub, modifier = Modifier.size(20.dp))
        Text(text, color = if (active) activeColor else Aurora.Sub, fontSize = ZestSize.body, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
fun SpeedDialog(speed: Float, skipSilence: Boolean, onSpeed: (Float) -> Unit, onSkipSilence: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.speed_title)) },
        text = {
            var tmp by remember(speed) { mutableFloatStateOf(speed) }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(speedLabel(tmp), fontSize = ZestSize.body)
                Slider(
                    value = tmp, onValueChange = { tmp = snapSpeed(it) }, onValueChangeFinished = { onSpeed(tmp) },
                    valueRange = 0.5f..3f, steps = 49,
                )
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f).forEach { s ->
                    Row(Modifier.fillMaxWidth().clickable { onSpeed(s) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = abs(speed - s) < 0.01f, onClick = null)
                        Text(speedLabel(s), modifier = Modifier.padding(start = 12.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.skip_silence), modifier = Modifier.weight(1f))
                    Switch(checked = skipSilence, onCheckedChange = { onSkipSilence() })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** موجة/سلايدر الوقت + عدّادات الوقت. هنا بس بنقرا [PlayerBus.position] عشان الشاشة الكبيرة ما تتعمللهاش recomposition كل نص ثانية. */
@Composable
internal fun SeekSection(
    trackId: Long, uri: android.net.Uri, trackDurationMs: Long, dur: Long, tint: Color?, waveform: Boolean, showRemaining: Boolean,
    onToggleRemaining: () -> Unit, onSeek: (Long) -> Unit,
) {
    var drag by remember(trackId) { mutableStateOf<Float?>(null) }
    val pos by PlayerBus.position.collectAsState()
    Column {
        if (waveform) {
            WaveformSeekBar(
                trackId = trackId,
                uri = uri,
                trackDurationMs = trackDurationMs,
                positionMs = pos,
                durationMs = dur,
                dragMs = drag,
                onDrag = { drag = it },
                onSeek = { onSeek(it); drag = null },
                accent = tint ?: Aurora.Accent,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            )
        } else {
            Slider(
                value = drag ?: pos.toFloat().coerceIn(0f, dur.toFloat()),
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { onSeek(it.toLong()) }; drag = null },
                valueRange = 0f..dur.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Aurora.Text,
                    activeTrackColor = tint ?: Aurora.Accent,
                    inactiveTrackColor = AuroraTone.fill,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val shown = drag?.toLong() ?: pos
            Text(formatTime(shown), color = Aurora.Sub, fontSize = ZestSize.body, fontWeight = FontWeight.Medium)
            Text(
                if (showRemaining) "-" + formatTime(dur - shown) else formatTime(dur),
                color = Aurora.Sub, fontSize = ZestSize.body, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { onToggleRemaining() },
            )
        }
    }
}

/** "N songs · الوقت المتبقي" في شاشة الطابور. */
@Composable
internal fun QueueSubtitle(ui: PlayerUi) {
    val pos by PlayerBus.position.collectAsState()
    val durs = remember(ui.queue) { ui.queue.map { it.durationMs } }
    val left = formatTotal(queueTimeMs(durs, ui.index, pos, ui.shuffle))
    Text(
        stringResource(R.string.n_songs, ui.queue.size) + " · " + if (ui.shuffle) left else stringResource(R.string.time_left, left),
        color = Aurora.Sub, fontSize = ZestSize.body,
    )
}
