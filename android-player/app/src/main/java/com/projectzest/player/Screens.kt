package com.projectzest.player

import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class Screen { LIBRARY, NOW, QUEUE }
enum class LibTab(@androidx.annotation.StringRes val labelRes: Int) {
    HOME(R.string.tab_home), SONGS(R.string.tab_songs), ARTISTS(R.string.tab_artists), ALBUMS(R.string.tab_albums), FOLDERS(R.string.tab_folders), PLAYLISTS(R.string.tab_playlists)
}
enum class DetailKind { ARTIST, ALBUM, FOLDER, FAVORITES, RECENT, TOP, HISTORY, PLAYLIST, DUPLICATES }
data class Detail(val kind: DetailKind, val key: String, val title: String)

/** حالة المكتبة (التاب/البحث/التفاصيل) عشان متضيعش لما نروح لشاشة التشغيل ونرجع. */
class LibState {
    var tab by mutableStateOf(LibTab.SONGS)
    /** آخر تاب مكتبة (Songs/Artists/Albums/Folders) كنت فيه، عشان زرار Library و Search في الشريط السفلي يرجّعوك له. */
    var libraryTab by mutableStateOf(LibTab.SONGS)
    var query by mutableStateOf("")
    var detail by mutableStateOf<Detail?>(null)
    var searchOpen by mutableStateOf(false)
    var durFilter by mutableIntStateOf(0)
    var fmtFilter by mutableStateOf("all")
}

/** بيحفظ حالة المكتبة (تاب/بحث/فلاتر/تفاصيل) عبر الدوران وإعادة إنشاء الـ Activity. */
val LibStateSaver: androidx.compose.runtime.saveable.Saver<LibState, Any> = androidx.compose.runtime.saveable.listSaver(
    save = { l ->
        listOf(
            l.tab.name, l.libraryTab.name, l.query, l.searchOpen, l.durFilter, l.fmtFilter,
            l.detail?.kind?.name ?: "", l.detail?.key ?: "", l.detail?.title ?: "",
        )
    },
    restore = { v ->
        LibState().also { l ->
            LibTab.entries.firstOrNull { it.name == v[0] }?.let { l.tab = it }
            LibTab.entries.firstOrNull { it.name == v[1] }?.let { l.libraryTab = it }
            l.query = v[2] as String
            l.searchOpen = v[3] as Boolean
            l.durFilter = v[4] as Int
            l.fmtFilter = v[5] as String
            DetailKind.entries.firstOrNull { it.name == v[6] }?.let { k -> l.detail = Detail(k, v[7] as String, v[8] as String) }
        }
    },
)

class LibActions(
    val play: (List<Track>, Int) -> Unit,
    val playShuffled: (List<Track>) -> Unit,
    val playNext: (Track) -> Unit,
    val addToQueue: (Track) -> Unit,
    /** يفتح تفاصيل فنان/ألبوم من قايمة الأغنية. */
    val openDetail: (Detail) -> Unit = {},
    /** إضافة قايمة كاملة لآخر الطابور برسالة واحدة. */
    val addAllToQueue: (List<Track>) -> Unit = {},
    /** رسالة Snackbar بزرار تراجع (حذف قايمة، إخفاء مجلد...). */
    val showUndo: (String, () -> Unit) -> Unit = { _, _ -> },
    /** مسح ملف الأغنية من الجهاز (نافذة تأكيد النظام على أندرويد 10+). */
    val deleteTrack: (Track) -> Unit = {},
)

internal val Pink = Aurora.Pink

@Composable
fun IconBtn(icon: ImageVector, desc: String, tint: Color = Aurora.Text, box: Dp = 48.dp, iconSize: Dp = 24.dp, stateDesc: String? = null, onClick: () -> Unit) {
    // الحد الأدنى لمنطقة اللمس 48dp حسب إرشادات Material
    val hit = if (box < 48.dp) 48.dp else box
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(hit).then(if (stateDesc != null) Modifier.semantics { stateDescription = stateDesc } else Modifier),
    ) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** مسافة سفلية للقوايم عشان آخر عنصر يطلع فوق الـ mini player العايم. */
val LocalListBottomPad = compositionLocalOf { 12.dp }
/**
 * الارتفاع الحي للدوك (بالبكسل) بعد ما شريط التنقل يستخبى/يظهر مع التمرير. بيتقرا في مرحلة الـ layout بس (offset)،
 * فالعناصر العايمة (زي pill الـ locate) بتتحرك مع الدوك من غير recomposition. null = مفيش دوك، استخدم [LocalListBottomPad].
 */
val LocalDockLive = compositionLocalOf<androidx.compose.runtime.MutableIntState?> { null }
/** مسافة علوية للقوايم عشان أول عنصر يبدأ تحت الهيدر العايم. */
val LocalListTopPad = compositionLocalOf { 0.dp }

/** أيقونة هيدر مدمجة (40dp) عشان تساع كذا أيقونة جنب العنوان. */
@Composable
fun HeaderIcon(icon: ImageVector, desc: String, tint: Color = Aurora.Sub, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun PlayButton(playing: Boolean, size: Int, fill: Color, onClick: () -> Unit) {
    // زر تشغيل بارز في المنتصف — منطقة لمس كبيرة + إطار زجاجي
    val box = maxOf(size, 64).dp
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    IconButton(onClick = onClick, interactionSource = press, modifier = Modifier.size(box).pressScale(press).clip(CircleShape).background(fill)) {
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            stringResource(if (playing) R.string.pause else R.string.play),
            tint = onFill(fill),
            modifier = Modifier.size((size * .52).dp),
        )
    }
}

/** صفوف وهمية أثناء تحميل المكتبة. */
@Composable
fun LibrarySkeleton(rows: Int = 8) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(rows) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(Aurora.rSm)).background(AuroraTone.fill))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(0.62f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(AuroraTone.fill))
                    Box(Modifier.fillMaxWidth(0.38f).height(10.dp).clip(RoundedCornerShape(6.dp)).background(AuroraTone.fillSoft))
                }
                Box(Modifier.width(36.dp).height(10.dp).clip(RoundedCornerShape(6.dp)).background(AuroraTone.fillSoft))
            }
        }
    }
}

// ───────────────────────── Mini player ─────────────────────────

/** شريط التشغيل اللي تحت المكتبة: غلاف + عنوان + سابق/تشغيل/تالي + شريط تقدّم أوضح. الضغط عليه يفتح Now Playing. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayer(
    ui: PlayerUi,
    t: Track,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onToggleFavorite: (Track) -> Unit = {},
    isFavorite: Boolean = false,
    modifier: Modifier = Modifier,
    docked: Boolean = false,   // جوه الدوك الموحّد: من غير خلفية وظل خاصين بيه، والتقدم تحت الصف
) {
    val dur = (if (ui.durationMs > 0) ui.durationMs else t.durationMs).coerceAtLeast(1)
    val posState = PlayerBus.position.collectAsState()   // بيتقرا في الرسم بس (من غير recomposition)
    val tint = rememberArtTint(t)
    var menu by remember { mutableStateOf(false) }
    val floatShape = RoundedCornerShape(Aurora.rXl)
    val floatBase = when {
        AuroraMode.light -> Aurora.LightBg
        AuroraMode.amoled -> Color.Black
        else -> Aurora.Bg
    }
    val surface = if (docked) Modifier else Modifier
        .shadow(14.dp, floatShape, clip = false)
        .background(floatBase, floatShape)
        .glass(Aurora.rXl)
        .background((tint ?: Aurora.Accent).copy(alpha = .16f))
    val progress: @Composable () -> Unit = {
        LinearProgressIndicator(
            progress = { (posState.value.toFloat() / dur).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = if (docked) 16.dp else 0.dp).height(3.dp),
            color = tint ?: Aurora.Accent,
            trackColor = AuroraTone.fill,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
    Box(modifier.fillMaxWidth().padding(vertical = if (docked) 0.dp else 8.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(surface)
                .pointerInput(t.id) {
                    var dx = 0f
                    val limit = 56.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onHorizontalDrag = { change, d -> change.consume(); dx += d },
                        onDragEnd = { if (dx < -limit) onNext() else if (dx > limit) onPrev() },
                    )
                }
                .combinedClickable(onClick = onOpen, onLongClick = { menu = true })
                .pointerInput(Unit) {
                    var total = 0f
                    val up = -64.dp.toPx()
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onVerticalDrag = { change, dy -> change.consume(); total += dy },
                        onDragEnd = { if (total < up) onOpen() },
                    )
                },
        ) {
            if (!docked) progress()
            Row(Modifier.padding(start = 14.dp, top = 10.dp, end = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtBox(t, 96, 12.dp, Modifier.coverShared().size(52.dp).clip(RoundedCornerShape(16.dp)))
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(t.title, color = Aurora.Text, maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold, fontSize = ZestSize.title, style = ContentDirStyle, modifier = Modifier.fadingMarquee())
                    Text(t.artist, color = Aurora.Sub, fontSize = ZestSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle, modifier = Modifier.padding(horizontal = MarqueeFade))
                }
                Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Aurora.Accent)) {
                    IconBtn(
                        if (ui.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(if (ui.playing) R.string.pause else R.string.play),
                        if (AuroraMode.light) Color.White else Aurora.Bg, 48.dp, 28.dp,
                    ) { onToggle() }
                }
                IconBtn(Icons.Rounded.SkipNext, stringResource(R.string.next), Aurora.Sub, 48.dp, 26.dp) { onNext() }
            }
            if (docked) progress()
        }
        if (menu) {
            val sPlayNext = stringResource(R.string.play_next)
            val sQueue = stringResource(R.string.add_to_queue)
            val sFav = stringResource(if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites)
            val sNow = stringResource(R.string.now_playing)
            ActionSheet(
                onDismiss = { menu = false },
                header = { TrackSheetHeader(t) },
                actions = listOf(
                    SheetAction(Icons.Rounded.SkipNext, sPlayNext) { onPlayNext(t) },
                    SheetAction(Icons.Rounded.QueueMusic, sQueue) { onAddToQueue(t) },
                    SheetAction(if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, sFav, tint = if (isFavorite) Pink else null) { onToggleFavorite(t) },
                    SheetAction(Icons.Rounded.PlayArrow, sNow) { onOpen() },
                ),
            )
        }
    }
}

@Composable
internal fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Aurora.Text)
            Text(subtitle, fontSize = ZestSize.caption, color = Aurora.Sub, modifier = Modifier.padding(top = 2.dp))
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = Aurora.Accent,
                uncheckedThumbColor = Aurora.Sub, uncheckedTrackColor = AuroraTone.fill, uncheckedBorderColor = AuroraTone.edge,
            ),
        )
    }
}

// ───────────────────────── Library ─────────────────────────

@Composable
fun NameDialog(title: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit, initial: String = "", label: String? = null) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text(label ?: stringResource(R.string.playlist_name)) }) },
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun PlaylistPicker(store: Store, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(store.playlists.isEmpty()) }
    if (creating) {
        NameDialog(stringResource(R.string.new_playlist), stringResource(R.string.create_and_add), onConfirm = { n -> store.createPlaylist(n)?.let(onPick) }, onDismiss = onDismiss)
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.add_to_playlist)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    store.playlists.keys.forEach { n -> TextButton(onClick = { onPick(n) }) { Text(n) } }
                    TextButton(onClick = { creating = true }) { Text(stringResource(R.string.plus_new_playlist)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun ActionChip(label: String, icon: ImageVector, modifier: Modifier, filled: Boolean = false, onClick: () -> Unit) {
    val ink = if (filled) onFill(Aurora.Accent) else Aurora.Text
    val surface = if (filled) modifier.clip(CircleShape).background(Aurora.Accent) else modifier.glass(Aurora.rPill)
    Row(surface.clickable(onClick = onClick).padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Text(label, color = ink, fontSize = ZestSize.body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
    }
}

/** شريحة صغيرة (أيقونة + كلمة) لاختصارات المكتبة: المفضّلة / الأحدث / الأكثر تشغيلًا. */
@Composable
fun MiniChip(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Aurora.rPill)
    Row(
        Modifier.clip(shape).background(AuroraTone.fill).border(1.dp, AuroraTone.edge, shape).clickable(onClick = onClick)
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, color = Aurora.Text, fontSize = ZestSize.caption, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
    }
}

/** أسود أو أبيض حسب الأعلى تباينًا فوق اللون. */
fun onFill(c: Color): Color = if (c.luminance() > .18f) Color.Black else Color.White

/** الزرار بيصغر سنة وأنت ضاغط. */
@Composable
fun Modifier.pressScale(source: androidx.compose.foundation.interaction.MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by androidx.compose.animation.core.animateFloatAsState(if (pressed) .94f else 1f, label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }
}
