package com.projectzest.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * تصميم الطابور A (الآن + التالي).
 * كارت "الآن" فوق، وتحته قايمة "التالي". من غير shuffle القايمة بتبدأ بعد الأغنية الحالية؛
 * ومع الـ shuffle ترتيب الطابور مش ترتيب التشغيل فبنعرض الطابور كله زي ما كان.
 */
fun queueUpcomingStart(index: Int, size: Int, shuffle: Boolean): Int =
    if (shuffle) 0 else (index + 1).coerceIn(0, size.coerceAtLeast(0))

/** كارت الأغنية الحالية: غلاف 72، عنوان 17، زرار تشغيل/إيقاف، وشريط تقدّم 4dp مع الوقت. */
@Composable
internal fun QueueNowCard(ui: PlayerUi, t: Track, onToggle: () -> Unit) {
    val pos by PlayerBus.position.collectAsState()
    val dur = (if (ui.durationMs > 0) ui.durationMs else t.durationMs).coerceAtLeast(1)
    Column(
        Modifier.fillMaxWidth().background(DockSurface, RoundedCornerShape(Aurora.rXl)).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtBox(t, 192, 30.dp, Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(t.title, color = Aurora.Text, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold, fontSize = ZestSize.section, style = ContentDirStyle, modifier = Modifier.titleMarquee())
                Text(t.artist, color = Aurora.Sub, fontSize = ZestSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).background(Aurora.Accent)) {
                IconBtn(
                    if (ui.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(if (ui.playing) R.string.pause else R.string.play),
                    if (AuroraMode.light) Color.White else Aurora.Bg, 48.dp, 28.dp,
                ) { onToggle() }
            }
        }
        // الشريط والوقت دايمًا يمين-لشمال زمنيًا (من البداية لليسار) حتى في الواجهة العربية
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(Modifier.padding(top = 12.dp)) {
                LinearProgressIndicator(
                    progress = { (pos.toFloat() / dur).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = Aurora.Accent,
                    trackColor = AuroraTone.fill,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(pos), color = Aurora.Sub, fontSize = ZestSize.caption)
                    Text(formatTime(dur), color = Aurora.Sub, fontSize = ZestSize.caption)
                }
            }
        }
    }
}

/** عنوان قسم "التالي" مع الوقت المتبقي. */
@Composable
internal fun QueueNextHeader(ui: PlayerUi) {
    val pos by PlayerBus.position.collectAsState()
    val durs = remember(ui.queue) { ui.queue.map { it.durationMs } }
    val left = formatTotal(queueTimeMs(durs, ui.index, pos, ui.shuffle))
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.next), color = Aurora.Text, fontSize = ZestSize.section, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.time_left, left), color = Aurora.Sub, fontSize = ZestSize.caption)
    }
}
