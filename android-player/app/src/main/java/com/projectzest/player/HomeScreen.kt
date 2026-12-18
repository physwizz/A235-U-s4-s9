package com.projectzest.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.absoluteValue

/**
 * تاب Home (تصميم A · كاروسيل):
 *  1) "كمّل من هنا": كاروسيل أغلفة (الأغنية الحالية/آخر أغنية في النص، والجيران باهتين على الجنبين) + العنوان والفنان تحتها.
 *  2) أربع اختصارات دايرية: المفضّلة / آخر تشغيل / أحدث إضافة / الأكثر تشغيلًا.
 *  3) صف "أحدث إضافة" بأغلفة 112dp. الضغط على غلاف بيشغّل الصف من عنده.
 * الهيدر (ZPlayer + تحديث + إعدادات) والـ dock السفلي (مشغّل مصغّر + تنقّل) بيتعملوا في LibraryScreen.
 */
@Composable
internal fun HomeTab(
    ui: PlayerUi,
    libById: Map<Long, Track>,
    store: Store,
    act: LibActions,
    lib: LibState,
    historyIds: List<Long>,
    topIds: List<Long>,
    onToggle: () -> Unit,
) {
    val recent = remember(ui.library) { ui.library.sortedByDescending { it.addedAt }.take(SHELF_SIZE) }
    val current = ui.current
    val carousel = remember(current, historyIds, libById) {
        carouselIds(current?.id, historyIds, CAROUSEL_SIZE).mapNotNull { id -> if (id == current?.id) current else libById[id] }
    }
    val favLabel = stringResource(R.string.favorites)
    val recentLabel = stringResource(R.string.recently_added)
    val topLabel = stringResource(R.string.most_played)
    val historyLabel = stringResource(R.string.recently_played)
    val historyCount = remember(historyIds, libById) { historyIds.count { it in libById } }

    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = LocalListTopPad.current, bottom = LocalListBottomPad.current),
    ) {
        if (carousel.isNotEmpty()) {
            item {
                Text(stringResource(R.string.continue_here), color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.section)
            }
            item { ContinueCarousel(carousel, ui, act, onToggle) }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ShortcutButton(Icons.Rounded.Favorite, favLabel, stringResource(R.string.n_songs, store.favorites.size), Pink, Modifier.weight(1f)) {
                    lib.detail = Detail(DetailKind.FAVORITES, "fav", favLabel)
                }
                ShortcutButton(Icons.Rounded.History, stringResource(R.string.home_last_played), stringResource(R.string.n_songs, historyCount), ShortcutTeal, Modifier.weight(1f)) {
                    lib.detail = Detail(DetailKind.HISTORY, "history", historyLabel)
                }
                ShortcutButton(Icons.Rounded.FiberNew, recentLabel, stringResource(R.string.n_songs, minOf(50, ui.library.size)), ShortcutOrange, Modifier.weight(1f)) {
                    lib.detail = Detail(DetailKind.RECENT, "recent", recentLabel)
                }
                ShortcutButton(Icons.Rounded.TrendingUp, topLabel, stringResource(R.string.n_songs, topIds.size), ShortcutPurple, Modifier.weight(1f)) {
                    lib.detail = Detail(DetailKind.TOP, "top", topLabel)
                }
            }
        }
        if (recent.isNotEmpty()) item {
            HomeShelf(recentLabel, recent, onSeeAll = { lib.detail = Detail(DetailKind.RECENT, "recent", recentLabel) }) { i -> act.play(recent, i) }
        }
    }
}

private const val SHELF_SIZE = 12
private const val CAROUSEL_SIZE = 10
internal val ShortcutTeal = Color(0xFF4FD3C4)
internal val ShortcutOrange = Color(0xFFFFAA72)
internal val ShortcutPurple = Color(0xFFC39BFF)

/**
 * ترتيب أغلفة الكاروسيل (ids): الأغنية الحالية الأول (لو فيه)، وبعدها سجل التشغيل من غير تكرار، بحد أقصى [max].
 * لو مفيش حالية بيبدأ من أحدث عنصر في السجل.
 */
internal fun carouselIds(currentId: Long?, historyIds: List<Long>, max: Int): List<Long> {
    if (max <= 0) return emptyList()
    val out = LinkedHashSet<Long>()
    if (currentId != null) out.add(currentId)
    for (id in historyIds) {
        if (out.size >= max) break
        out.add(id)
    }
    return out.take(max)
}

/** كاروسيل "كمّل من هنا": الغلاف اللي في النص كبير، والجيران أصغر وباهتين. ضغطة على الغلاف = تشغيل/إيقاف (أو تشغيل من هنا). */
@Composable
private fun ContinueCarousel(tracks: List<Track>, ui: PlayerUi, act: LibActions, onToggle: () -> Unit) {
    val state = rememberPagerState(pageCount = { tracks.size })
    // لما الأغنية الحالية تتغيّر نرجع للغلاف الأول
    LaunchedEffect(tracks.firstOrNull()?.id) { if (tracks.isNotEmpty()) state.scrollToPage(0) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fullW = maxWidth
        val coverW = (fullW * 0.7f).coerceAtMost(250.dp)
        val coverH = coverW * 0.96f
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                state = state,
                modifier = Modifier.fillMaxWidth().height(coverH),
                contentPadding = PaddingValues(horizontal = (fullW - coverW) / 2),
                pageSize = PageSize.Fixed(coverW),
                pageSpacing = 12.dp,
                verticalAlignment = Alignment.CenterVertically,
                key = { tracks[it].id },
            ) { page ->
                val t = tracks[page]
                val isCurrent = ui.current?.id == t.id
                val playing = ui.playing && isCurrent
                Box(
                    Modifier.width(coverW).height(coverH)
                        .graphicsLayer {
                            val near = 1f - ((state.currentPage - page) + state.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                            val s = lerp(.72f, 1f, near)
                            scaleX = s; scaleY = s
                            alpha = lerp(.35f, 1f, near)
                        }
                        .clip(RoundedCornerShape(30.dp))
                        .clickable { if (isCurrent) onToggle() else act.play(tracks, page) }
                        .semantics { contentDescription = t.title },
                ) {
                    ArtBox(t, 640, 70.dp, Modifier.fillMaxSize(), fadeMs = 0)
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp).clip(CircleShape).background(Aurora.Accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            stringResource(if (playing) R.string.pause else R.string.play),
                            tint = onFill(Aurora.Accent),
                        )
                    }
                }
            }
            val shown = tracks[state.currentPage.coerceIn(0, tracks.lastIndex)]
            Text(
                shown.title, color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.section, textAlign = TextAlign.Center,
                maxLines = 1, softWrap = false, style = ContentDirStyle,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).titleMarquee(),
            )
            Text(
                shown.artist, color = Aurora.Sub, fontSize = ZestSize.body, textAlign = TextAlign.Center,
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** زرار اختصار دايري (52dp) بأيقونة ملوّنة وتحته اسمه. الوصف الصوتي فيه عدد الأغاني. */
@Composable
private fun ShortcutButton(icon: ImageVector, label: String, count: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(Aurora.rMd)).clickable(onClick = onClick).padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label, $count" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(AuroraTone.fill), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Text(label, color = Aurora.Text, fontSize = ZestSize.caption, lineHeight = 16.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HomeShelf(title: String, tracks: List<Track>, onSeeAll: () -> Unit, onPlay: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.section, modifier = Modifier.weight(1f))
            TextButton(onClick = onSeeAll) { Text(stringResource(R.string.see_all), color = Aurora.Accent, fontSize = ZestSize.body) }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { i, t ->
                // الـ clip المدوّر بيقص زاوية الكارت السفلية، فالنص لازم يبقى جوه حواف آمنة (padding) عشان أول حرف من اسم الفنان ما يتاكلش
                Column(Modifier.width(112.dp).clip(RoundedCornerShape(Aurora.rMd)).clickable { onPlay(i) }.padding(bottom = 6.dp)) {
                    ArtBox(t, 256, 28.dp, Modifier.size(112.dp).clip(RoundedCornerShape(Aurora.rMd)), fadeMs = 0)
                    Text(t.title, color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp))
                    Text(t.artist, color = Aurora.Sub, fontSize = ZestSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
}
