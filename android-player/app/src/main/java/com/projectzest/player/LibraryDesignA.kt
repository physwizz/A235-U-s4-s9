package com.projectzest.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * تصميم المكتبة A (كبسولات + قائمة): عناصره المشتركة.
 * الألوان من Aurora عشان تتبع الثيم (فاتح / AMOLED / ألوان النظام)، والقيم الثابتة هي ألوان التصميم الداكن الافتراضي.
 */

/** خلفية الكبسولة غير المختارة. */
val LibPillIdle: Color get() = if (AuroraMode.light) AuroraTone.fill else Color(0xFF171A2C)

/** سطح الدوك (المشغّل المصغّر + التنقل). */
val DockSurface: Color
    get() = when {
        AuroraMode.light -> Aurora.LightBg
        AuroraMode.amoled -> Color.Black
        else -> Color(0xFF171A2C)
    }

/** كبسولة تاب: ارتفاع 44 ونصف قطر 22؛ المختارة بلون Aurora.Accent ونص غامق. */
@Composable
fun LibPill(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val onAccent = if (AuroraMode.light) Color.White else Aurora.Bg
    // الخط بيكبر مع إعداد الجهاز لحد 1.15 بس، عشان الأربع تابات يفضلوا في صف واحد
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val size = (14f * minOf(fontScale, 1.15f) / fontScale).sp
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) Aurora.Accent else LibPillIdle)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (selected) onAccent else Aurora.Sub, fontSize = size, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** اسم ترتيب الأغاني الحالي (للسطر "ترتيب: الاسم"). */
fun songSortLabelRes(s: SongSort): Int = when (s) {
    SongSort.TITLE -> R.string.sort_title
    SongSort.ARTIST -> R.string.sort_artist
    SongSort.NEWEST -> R.string.sort_newest
    SongSort.LONGEST -> R.string.sort_longest
}
